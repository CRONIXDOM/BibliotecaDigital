package com.practica.svc_catalogo;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
public class LibroControlador {

	private final LibroServicio servicio;

	public LibroControlador(LibroServicio servicio) {
		this.servicio = servicio;
	}

	@GetMapping("/libros/{isbn}")
	public ResponseEntity<?> buscar(@PathVariable String isbn) {
		Map<String, Object> respuesta = servicio.buscarPorIsbn(isbn);
		if (respuesta == null) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(Map.of("error", "No existe un libro con ISBN " + isbn));
		}
		return ResponseEntity.ok(respuesta);
	}

	@PostMapping("/libros")
	public ResponseEntity<?> crear(@Valid @RequestBody Libro libro) {
		boolean yaExistia = servicio.existe(libro.getIsbn());
		Libro guardado = servicio.guardar(libro);

		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("mensaje", yaExistia ? "Libro actualizado" : "Libro registrado");
		respuesta.put("datos", guardado);
		return ResponseEntity.status(yaExistia ? HttpStatus.OK : HttpStatus.CREATED).body(respuesta);
	}

	@GetMapping("/catalogo/health")
	public Map<String, Object> salud() {
		Map<String, Object> respuesta = new LinkedHashMap<>();
		respuesta.put("servicio", "svc-catalogo");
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
