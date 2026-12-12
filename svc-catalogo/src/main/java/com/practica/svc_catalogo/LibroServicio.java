package com.practica.svc_catalogo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LibroServicio {

	public static final String FUENTE_BD = "BASE DE DATOS (~80ms)";
	public static final String FUENTE_CACHE = "CACHE Redis (~2ms)";
	private static final String PREFIJO_CLAVE = "libro:";

	private final LibroRepositorio repositorio;
	private final StringRedisTemplate redis;
	private final long ttlSegundos;

	public LibroServicio(LibroRepositorio repositorio, StringRedisTemplate redis,
						 @Value("${cache.ttl-segundos:60}") long ttlSegundos) {
		this.repositorio = repositorio;
		this.redis = redis;
		this.ttlSegundos = ttlSegundos;
	}

	/** Carga libros de ejemplo en PostgreSQL la primera vez que arranca el servicio. */
	@EventListener(ApplicationReadyEvent.class)
	public void cargarDatosIniciales() {
		if (repositorio.count() > 0) {
			return;
		}
		repositorio.saveAll(List.of(
				new Libro("978-3-16-148410-0", "Cien Años de Soledad", "Gabriel García Márquez",
						"Realismo mágico", 1967, true, 5, 3),
				new Libro("978-84-376-0494-7", "Rayuela", "Julio Cortázar",
						"Novela", 1963, true, 3, 3),
				new Libro("978-9978-67-001-2", "Huasipungo", "Jorge Icaza",
						"Indigenismo", 1934, false, 4, 0)));
	}

	/** Patrón cache-aside: primero Redis; si no está, se consulta PostgreSQL y se guarda en Redis. */
	public Map<String, Object> buscarPorIsbn(String isbn) {
		long inicio = System.currentTimeMillis();
		String clave = PREFIJO_CLAVE + isbn;

		// 1. Consultar la caché
		try {
			Map<Object, Object> enCache = redis.opsForHash().entries(clave);
			if (!enCache.isEmpty()) {
				return armarRespuesta(FUENTE_CACHE, inicio, Libro.desdeMapa(enCache));
			}
		} catch (Exception e) {
			System.err.println("Redis no disponible, se consulta la BD: " + e.getMessage());
		}

		// 2. Consultar la base de datos (con la misma latencia de ~80ms de la práctica guiada)
		simularLatenciaBd();
		Optional<Libro> encontrado = repositorio.findById(isbn);
		if (encontrado.isEmpty()) {
			return null;
		}
		Libro libro = encontrado.get();

		// 3. Guardar en caché con TTL
		try {
			redis.opsForHash().putAll(clave, libro.aMapa());
			redis.expire(clave, Duration.ofSeconds(ttlSegundos));
		} catch (Exception e) {
			System.err.println("No se pudo guardar en Redis: " + e.getMessage());
		}
		return armarRespuesta(FUENTE_BD, inicio, libro);
	}

	public Libro guardar(Libro libro) {
		if (libro.getCopiasTotales() == null) {
			libro.setCopiasTotales(1);
		}
		if (libro.getCopiasDisponibles() == null) {
			libro.setCopiasDisponibles(libro.getCopiasTotales());
		}
		libro.setDisponible(libro.getCopiasDisponibles() > 0);
		Libro guardado = repositorio.save(libro);
		// Si el libro ya estaba en caché, se invalida para no devolver datos viejos
		eliminarDeCache(PREFIJO_CLAVE + libro.getIsbn());
		return guardado;
	}

	public boolean existe(String isbn) {
		return repositorio.existsById(isbn);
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

	private void eliminarDeCache(String clave) {
		try {
			redis.delete(clave);
		} catch (Exception e) {
			System.err.println("No se pudo invalidar la caché: " + e.getMessage());
		}
	}

	private Map<String, Object> armarRespuesta(String fuente, long inicio, Libro libro) {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("fuente", fuente);
		respuesta.put("tiempoMs", System.currentTimeMillis() - inicio);
		respuesta.put("ttlSegundos", ttlSegundos);
		respuesta.put("datos", libro);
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
