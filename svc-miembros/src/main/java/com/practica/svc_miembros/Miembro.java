package com.practica.svc_miembros;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "miembros")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Miembro {

	@Id
	private String id;

	@NotBlank(message = "nombre es obligatorio")
	private String nombre;

	@NotBlank(message = "email es obligatorio")
	@Email(message = "email no tiene un formato válido")
	private String email;

	@Pattern(regexp = "ESTUDIANTE|DOCENTE|EXTERNO",
			message = "tipoMiembro debe ser ESTUDIANTE, DOCENTE o EXTERNO")
	private String tipoMiembro;

	private String fechaRegistro;
	private Integer prestamosActivos;

	/** Convierte el miembro en un mapa de texto para guardarlo como hash en Redis. */
	public Map<String, String> aMapa() {
		Map<String, String> mapa = new HashMap<>();
		poner(mapa, "id", id);
		poner(mapa, "nombre", nombre);
		poner(mapa, "email", email);
		poner(mapa, "tipoMiembro", tipoMiembro);
		poner(mapa, "fechaRegistro", fechaRegistro);
		poner(mapa, "prestamosActivos", prestamosActivos);
		return mapa;
	}

	/** Reconstruye el miembro a partir del hash leído de Redis. */
	public static Miembro desdeMapa(Map<Object, Object> mapa) {
		String prestamos = texto(mapa, "prestamosActivos");
		return new Miembro(texto(mapa, "id"), texto(mapa, "nombre"), texto(mapa, "email"),
				texto(mapa, "tipoMiembro"), texto(mapa, "fechaRegistro"),
				prestamos == null ? null : Integer.valueOf(prestamos));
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
}
