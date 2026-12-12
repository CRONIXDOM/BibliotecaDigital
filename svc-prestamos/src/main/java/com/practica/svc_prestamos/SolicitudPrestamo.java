package com.practica.svc_prestamos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Cuerpo del POST /prestamos: {"isbn": "...", "miembroId": "...", "diasPrestamo": 14 (opcional)} */
@Data
public class SolicitudPrestamo {

	@NotBlank(message = "isbn es obligatorio")
	private String isbn;

	@NotBlank(message = "miembroId es obligatorio")
	private String miembroId;

	@Min(value = 1, message = "diasPrestamo debe ser mayor a 0")
	private Integer diasPrestamo;
}
