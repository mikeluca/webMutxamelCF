package com.mikedev.mutxamelcf.model;

/**
 * Lo que las estadísticas públicas necesitan de un jugador además de {@link JugadorFicha}: dorsal de la temporada (el
 * de JUGADOR_TEMPORADA si lo hay), posición, año de nacimiento y equipo actual.
 */
public record JugadorEstadistico(Long id, Integer dorsal, String posicion, Integer anioNacimiento, Long equipoId) {
}
