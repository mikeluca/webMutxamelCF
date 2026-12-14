package com.mikedev.mutxamelcf.model;

/** Una fila de PARTIDO_ESTADISTICAS_JUGADOR: goles, amarillas y roja (0/1) del jugador en un partido. */
public record EstadisticaPartidoJugador(Long partidoId, Long jugadorId, int goles, int amarillas, int rojas) {
}
