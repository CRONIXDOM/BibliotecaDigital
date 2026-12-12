package com.practica.svc_catalogo;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "libros")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Libro {

	@Id
	@NotBlank(message = "isbn es obligatorio")
	private String isbn;

	@NotBlank(message = "titulo es obligatorio")
	private String titulo;

	private String autor;
	private String genero;
	private Integer anioPublicacion;
	private Boolean disponible;

	@Min(value = 0, message = "copiasTotales no puede ser negativo")
	private Integer copiasTotales;

	@Min(value = 0, message = "copiasDisponibles no puede ser negativo")
	private Integer copiasDisponibles;

	/** Convierte el libro en un mapa de texto para guardarlo como hash en Redis. */
	public Map<String, String> aMapa() {
		Map<String, String> mapa = new HashMap<>();
		poner(mapa, "isbn", isbn);
		poner(mapa, "titulo", titulo);
		poner(mapa, "autor", autor);
		poner(mapa, "genero", genero);
		poner(mapa, "anioPublicacion", anioPublicacion);
		poner(mapa, "disponible", disponible);
		poner(mapa, "copiasTotales", copiasTotales);
		poner(mapa, "copiasDisponibles", copiasDisponibles);
		return mapa;
	}

	/** Reconstruye el libro a partir del hash leído de Redis. */
	public static Libro desdeMapa(Map<Object, Object> mapa) {
		String disponible = texto(mapa, "disponible");
		return new Libro(texto(mapa, "isbn"), texto(mapa, "titulo"), texto(mapa, "autor"),
				texto(mapa, "genero"), entero(mapa, "anioPublicacion"),
				disponible == null ? null : Boolean.valueOf(disponible),
				entero(mapa, "copiasTotales"), entero(mapa, "copiasDisponibles"));
	}

	private static void poner(Map<String, String> mapa, String clave, Object valor) {
		if (valor != null) {
			mapa.put(clave, valor.toString());
		}
	}

	private static String texto(Map<Object, Object> mapa, String clave) {
		Object valor = mapa.get(clave);
		return valor == null ? null : valor.toString();
	}

	private static Integer entero(Map<Object, Object> mapa, String clave) {
		String valor = texto(mapa, clave);
		return valor == null ? null : Integer.valueOf(valor);
	}
}
