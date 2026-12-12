package com.practica.svc_prestamos;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class PrestamoServicio {

	public static final String FUENTE_BD = "BASE DE DATOS (~80ms)";
	public static final String FUENTE_CACHE = "CACHE Redis (~2ms)";
	private static final String PREFIJO_CLAVE = "prestamo:";

	// Mismo formato del enunciado: "Fri Jun 05 2026"
	private static final DateTimeFormatter FORMATO_FECHA =
			DateTimeFormatter.ofPattern("EEE MMM dd yyyy", Locale.ENGLISH);

	private final PrestamoRepositorio repositorio;
	private final StringRedisTemplate redis;
	private final long ttlSegundos;
	private final int diasPorDefecto;

	public PrestamoServicio(PrestamoRepositorio repositorio, StringRedisTemplate redis,
							@Value("${cache.ttl-segundos:60}") long ttlSegundos,
							@Value("${prestamo.dias-por-defecto:14}") int diasPorDefecto) {
		this.repositorio = repositorio;
		this.redis = redis;
		this.ttlSegundos = ttlSegundos;
		this.diasPorDefecto = diasPorDefecto;
	}

	/** Carga préstamos de ejemplo en PostgreSQL la primera vez que arranca el servicio. */
	@EventListener(ApplicationReadyEvent.class)
	public void cargarDatosIniciales() {
		if (repositorio.count() > 0) {
			return;
		}
		LocalDate hoy = LocalDate.now();
		repositorio.saveAll(List.of(
				// Préstamo vigente
				new Prestamo("PRE-1001", "978-3-16-148410-0", "M001",
						formatear(hoy.minusDays(3)), formatear(hoy.plusDays(11)), null, "ACTIVO"),
				// Préstamo vencido (se mostrará como ATRASADO)
				new Prestamo("PRE-1002", "978-84-376-0494-7", "M002",
						formatear(hoy.minusDays(20)), formatear(hoy.minusDays(6)), null, "ACTIVO")));
	}

	/** Patrón cache-aside: primero Redis; si no está, se consulta PostgreSQL y se guarda en Redis. */
	public Map<String, Object> buscarPorId(String id) {
		long inicio = System.currentTimeMillis();
		String clave = PREFIJO_CLAVE + id;

		// 1. Consultar la caché
		try {
			Map<Object, Object> enCache = redis.opsForHash().entries(clave);
			if (!enCache.isEmpty()) {
				return armarRespuesta(FUENTE_CACHE, inicio, Prestamo.desdeMapa(enCache));
			}
		} catch (Exception e) {
			System.err.println("Redis no disponible, se consulta la BD: " + e.getMessage());
		}

		// 2. Consultar la base de datos (con la misma latencia de ~80ms de la práctica guiada)
		simularLatenciaBd();
		Optional<Prestamo> encontrado = repositorio.findById(id);
		if (encontrado.isEmpty()) {
			return null;
		}
		Prestamo prestamo = actualizarSiEstaAtrasado(encontrado.get());

		// 3. Guardar en caché con TTL
		try {
			redis.opsForHash().putAll(clave, prestamo.aMapa());
			redis.expire(clave, Duration.ofSeconds(ttlSegundos));
		} catch (Exception e) {
			System.err.println("No se pudo guardar en Redis: " + e.getMessage());
		}
		return armarRespuesta(FUENTE_BD, inicio, prestamo);
	}

	public Prestamo crear(SolicitudPrestamo solicitud) {
		LocalDate hoy = LocalDate.now();
		int dias = solicitud.getDiasPrestamo() == null ? diasPorDefecto : solicitud.getDiasPrestamo();

		Prestamo prestamo = new Prestamo();
		prestamo.setId("PRE-" + System.currentTimeMillis());
		prestamo.setIsbn(solicitud.getIsbn());
		prestamo.setMiembroId(solicitud.getMiembroId());
		prestamo.setFechaPrestamo(formatear(hoy));
		prestamo.setFechaDevolucionEstimada(formatear(hoy.plusDays(dias)));
		prestamo.setFechaDevolucionReal(null);
		prestamo.setEstado("ACTIVO");
		return repositorio.save(prestamo);
	}

	/** Devuelve null si no existe el préstamo. Lanza IllegalStateException si ya fue devuelto. */
	public Prestamo devolver(String id) {
		Optional<Prestamo> encontrado = repositorio.findById(id);
		if (encontrado.isEmpty()) {
			return null;
		}
		Prestamo prestamo = encontrado.get();
		if ("DEVUELTO".equals(prestamo.getEstado())) {
			throw new IllegalStateException("El préstamo " + id + " ya fue devuelto");
		}
		prestamo.setFechaDevolucionReal(formatear(LocalDate.now()));
		prestamo.setEstado("DEVUELTO");
		Prestamo guardado = repositorio.save(prestamo);

		// Se invalida la caché para que la siguiente consulta traiga el estado actualizado
		try {
			redis.delete(PREFIJO_CLAVE + id);
		} catch (Exception e) {
			System.err.println("No se pudo invalidar la caché: " + e.getMessage());
		}
		return guardado;
	}

	public String estadoRedis() {
		try (RedisConnection conexion = redis.getRequiredConnectionFactory().getConnection()) {
			return "PONG".equalsIgnoreCase(conexion.ping()) ? "UP" : "DOWN";
		} catch (Exception e) {
			return "DOWN";
		}
	}

	public String estadoBaseDatos() {
		try {
			repositorio.count();
			return "UP";
		} catch (Exception e) {
			return "DOWN";
		}
	}

	/** Si un préstamo activo pasó su fecha límite, se marca como ATRASADO en la base. */
	private Prestamo actualizarSiEstaAtrasado(Prestamo prestamo) {
		if (!"ACTIVO".equals(prestamo.getEstado())) {
			return prestamo;
		}
		LocalDate limite = LocalDate.parse(prestamo.getFechaDevolucionEstimada(), FORMATO_FECHA);
		if (LocalDate.now().isAfter(limite)) {
			prestamo.setEstado("ATRASADO");
			return repositorio.save(prestamo);
		}
		return prestamo;
	}

	private String formatear(LocalDate fecha) {
		return fecha.format(FORMATO_FECHA);
	}

	private Map<String, Object> armarRespuesta(String fuente, long inicio, Prestamo prestamo) {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("fuente", fuente);
		respuesta.put("tiempoMs", System.currentTimeMillis() - inicio);
		respuesta.put("ttlSegundos", ttlSegundos);
		respuesta.put("datos", prestamo);
		return respuesta;
	}

	private void simularLatenciaBd() {
		try {
			Thread.sleep(80);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
