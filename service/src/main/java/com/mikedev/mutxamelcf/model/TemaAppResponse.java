package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/**
 * Un tema de la app para la lista. {@code estado}: ACTIVO (hoy cae en sus fechas), PROXIMO o PASADO. {@code oculto}:
 * todos sus días los cubre otro tema que gana (no se vería nunca). {@code ganaHoy}: es el tema que sale hoy.
 */
public record TemaAppResponse(Long id, String nombre, String tema, String etiqueta, LocalDate fechaInicio,
        LocalDate fechaFin, long dias, String estado, boolean oculto, boolean ganaHoy) {
}
