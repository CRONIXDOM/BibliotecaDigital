package com.practica.svc_prestamos;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "prestamos")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Prestamo {

	@Id
	private String id;
	private String isbn;
	private String miembroId;
	private String fechaPrestamo;
	private String fechaDevolucionEstimada;
	private String fechaDevolucionReal;
	private String estado; // ACTIVO / DEVUELTO / ATRASADO

	/** Convierte el préstamo en un mapa de texto para guardarlo como hash en Redis. */
	public Map<String, String> aMapa() {
		Map<String, String> mapa = new HashMap<>();
		poner(mapa, "id", id);
		poner(mapa, "isbn", isbn);
		poner(mapa, "miembroId", miembroId);
		poner(mapa, "fechaPrestamo", fechaPrestamo);
		poner(mapa, "fechaDevolucionEstimada", fechaDevolucionEstimada);
		poner(mapa, "fechaDevolucionReal", fechaDevolucionReal);
		poner(mapa, "estado", estado);
		return mapa;
	}

	/** Reconstruye el préstamo a partir del hash leído de Redis. */
	public static Prestamo desdeMapa(Map<Object, Object> mapa) {
		return new Prestamo(texto(mapa, "id"), texto(mapa, "isbn"), texto(mapa, "miembroId"),
				texto(mapa, "fechaPrestamo"), texto(mapa, "fechaDevolucionEstimada"),
				texto(mapa, "fechaDevolucionReal"), texto(mapa, "estado"));
	}

	private static void poner(Map<String, String> mapa, String clave, String valor) {
		if (valor != null) {
			mapa.put(clave, valor);
		}
	}

	private static String texto(Map<Object, Object> mapa, String clave) {
		Object valor = mapa.get(clave);
		return valor == null ? null : valor.toString();
	}
}
