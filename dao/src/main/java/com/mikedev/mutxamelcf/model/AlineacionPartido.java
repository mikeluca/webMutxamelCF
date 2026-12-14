package com.mikedev.mutxamelcf.model;

/** Una fila de PARTIDO_ALINEACION con el partido al que pertenece (para leer todos los partidos de golpe). */
public record AlineacionPartido(Long partidoId, Long jugadorId, boolean titular) {
}
