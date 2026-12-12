package com.practica.svc_miembros;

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
public class MiembroServicio {

	public static final String FUENTE_BD = "BASE DE DATOS (~80ms)";
	public static final String FUENTE_CACHE = "CACHE Redis (~2ms)";
	private static final String PREFIJO_CLAVE = "miembro:";

	private static final DateTimeFormatter FORMATO_FECHA =
			DateTimeFormatter.ofPattern("EEE MMM dd yyyy", Locale.ENGLISH);

	private final MiembroRepositorio repositorio;
	private final StringRedisTemplate redis;
	private final long ttlSegundos;

	public MiembroServicio(MiembroRepositorio repositorio, StringRedisTemplate redis,
						   @Value("${cache.ttl-segundos:120}") long ttlSegundos) {
		this.repositorio = repositorio;
		this.redis = redis;
		this.ttlSegundos = ttlSegundos;
	}

	/** Carga miembros de ejemplo en PostgreSQL la primera vez que arranca el servicio. */
	@EventListener(ApplicationReadyEvent.class)
	public void cargarDatosIniciales() {
		if (repositorio.count() > 0) {
			return;
		}
		repositorio.saveAll(List.of(
				new Miembro("M001", "Carla Mendoza", "carla.mendoza@uisrael.edu.ec", "ESTUDIANTE",
						formatear(LocalDate.of(2026, 1, 12)), 1),
				new Miembro("M002", "Luis Andrade", "luis.andrade@uisrael.edu.ec", "DOCENTE",
						formatear(LocalDate.of(2025, 9, 3)), 1),
				new Miembro("M003", "Ana Torres", "ana.torres@gmail.com", "EXTERNO",
						formatear(LocalDate.of(2026, 3, 20)), 0)));
	}

	/** Patrón cache-aside: primero Redis; si no está, se consulta PostgreSQL y se guarda en Redis. */
	public Map<String, Object> buscarPorId(String id) {
		long inicio = System.currentTimeMillis();
		String clave = PREFIJO_CLAVE + id;

		// 1. Consultar la caché
		try {
			Map<Object, Object> enCache = redis.opsForHash().entries(clave);
			if (!enCache.isEmpty()) {
				return armarRespuesta(FUENTE_CACHE, inicio, Miembro.desdeMapa(enCache));
			}
		} catch (Exception e) {
			System.err.println("Redis no disponible, se consulta la BD: " + e.getMessage());
		}

		// 2. Consultar la base de datos (con la misma latencia de ~80ms de la práctica guiada)
		simularLatenciaBd();
		Optional<Miembro> encontrado = repositorio.findById(id);
		if (encontrado.isEmpty()) {
			return null;
		}
		Miembro miembro = encontrado.get();

		// 3. Guardar en caché con TTL
		try {
			redis.opsForHash().putAll(clave, miembro.aMapa());
			redis.expire(clave, Duration.ofSeconds(ttlSegundos));
		} catch (Exception e) {
			System.err.println("No se pudo guardar en Redis: " + e.getMessage());
		}
		return armarRespuesta(FUENTE_BD, inicio, miembro);
	}

	public Miembro crear(Miembro datos) {
		Miembro miembro = new Miembro();
		miembro.setId(siguienteId());
		miembro.setNombre(datos.getNombre());
		miembro.setEmail(datos.getEmail());
		miembro.setTipoMiembro(datos.getTipoMiembro() == null ? "ESTUDIANTE" : datos.getTipoMiembro());
		miembro.setFechaRegistro(formatear(LocalDate.now()));
		miembro.setPrestamosActivos(0);
		return repositorio.save(miembro);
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

	/** Genera el siguiente id con formato M001, M002, ... */
	private String siguienteId() {
		long numero = repositorio.count() + 1;
		String id = String.format("M%03d", numero);
		while (repositorio.existsById(id)) {
			numero++;
			id = String.format("M%03d", numero);
		}
		return id;
	}

	private String formatear(LocalDate fecha) {
		return fecha.format(FORMATO_FECHA);
	}

	private Map<String, Object> armarRespuesta(String fuente, long inicio, Miembro miembro) {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("fuente", fuente);
		respuesta.put("tiempoMs", System.currentTimeMillis() - inicio);
		respuesta.put("ttlSegundos", ttlSegundos);
		respuesta.put("datos", miembro);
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
