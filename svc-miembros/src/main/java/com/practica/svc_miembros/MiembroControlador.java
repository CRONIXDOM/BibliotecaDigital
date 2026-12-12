package com.practica.svc_miembros;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
public class MiembroControlador {

	private final MiembroServicio servicio;

	public MiembroControlador(MiembroServicio servicio) {
		this.servicio = servicio;
	}

	@GetMapping("/miembros/{id}")
	public ResponseEntity<?> buscar(@PathVariable String id) {
		Map<String, Object> respuesta = servicio.buscarPorId(id);
		if (respuesta == null) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(Map.of("error", "No existe el miembro " + id));
		}
		return ResponseEntity.ok(respuesta);
	}

	/** Cuerpo esperado: {"nombre": "...", "email": "...", "tipoMiembro": "ESTUDIANTE|DOCENTE|EXTERNO"} */
	@PostMapping("/miembros")
	public ResponseEntity<?> crear(@Valid @RequestBody Miembro datos) {
		Miembro miembro = servicio.crear(datos);

		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("mensaje", "Miembro registrado");
		respuesta.put("datos", miembro);
		return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
	}

	@GetMapping("/miembros/health")
	public Map<String, Object> salud() {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("servicio", "svc-miembros");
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
