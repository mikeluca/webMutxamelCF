package com.mikedev.mutxamelcf.model;

/** Un equipo tal como lo necesita el cuadrante de horarios: su orden en el club y si está activo en la temporada. */
public record EquipoDeHorario(Long id, String nombre, String categoria, String deporte, String orden, boolean activo) {
}
