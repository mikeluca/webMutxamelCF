package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/** Un festivo que cae en el rango del calendario de un equipo, para pintarlo (los periodos pueden empezar antes o acabar después). */
public record FestivoEnRango(String nombre, LocalDate fechaInicio, LocalDate fechaFin) {
}
