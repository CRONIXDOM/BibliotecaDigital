package com.practica.svc_prestamos;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
public class PrestamoControlador {

	private final PrestamoServicio servicio;

	public PrestamoControlador(PrestamoServicio servicio) {
		this.servicio = servicio;
	}

	@PostMapping("/prestamos")
	public ResponseEntity<?> crear(@Valid @RequestBody SolicitudPrestamo solicitud) {
		Prestamo prestamo = servicio.crear(solicitud);

		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("mensaje", "Préstamo registrado");
		respuesta.put("datos", prestamo);
		return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
	}

	@GetMapping("/prestamos/{id}")
	public ResponseEntity<?> buscar(@PathVariable String id) {
		Map<String, Object> respuesta = servicio.buscarPorId(id);
		if (respuesta == null) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(Map.of("error", "No existe el préstamo " + id));
		}
		return ResponseEntity.ok(respuesta);
	}

	@PutMapping("/prestamos/{id}/devolver")
	public ResponseEntity<?> devolver(@PathVariable String id) {
		try {
			Prestamo prestamo = servicio.devolver(id);
			if (prestamo == null) {
				return ResponseEntity.status(HttpStatus.NOT_FOUND)
						.body(Map.of("error", "No existe el préstamo " + id));
			}
			Map<String, Object> respuesta = new LinkedHashMap<>();
			respuesta.put("mensaje", "Libro devuelto correctamente");
			respuesta.put("datos", prestamo);
			return ResponseEntity.ok(respuesta);
		} catch (IllegalStateException e) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
		}
	}

	@GetMapping("/prestamos/health")
	public Map<String, Object> salud() {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("servicio", "svc-prestamos");
		respuesta.put("estado", "UP");
		respuesta.put("redis", servicio.estadoRedis());
		respuesta.put("baseDatos", servicio.estadoBaseDatos());
		return respuesta;
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, String>> datosInvalidos(MethodArgumentNotValidException e) {
		String mensaje = e.getBindingResult().getFieldErrors().stream()
				.map(error -> error.getDefaultMessage())
				.collect(Collectors.joining(", "));
		return ResponseEntity.badRequest().body(Map.of("error", mensaje));
	}
}
