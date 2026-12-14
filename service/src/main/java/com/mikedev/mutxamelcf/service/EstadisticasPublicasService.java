package com.mikedev.mutxamelcf.service;

import java.util.List;

import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO;

/** Estadísticas públicas de la temporada (docs/estadisticas-publicas.md). Sin sesión: solo datos publicables. */
public interface EstadisticasPublicasService {

    /** Los equipos con estadísticas públicas: los de estadisticas.publicas.equipos que además admiten estadísticas (F11). */
    List<EquipoEstadisticasPublicasDTO> equipos();

    /** Las del equipo; null si no tiene estadísticas públicas (404). */
    EstadisticasTemporadaEquipoDTO estadisticasEquipo(Long equipoId);

    /**
     * Las del jugador; null si nunca ha estado en la alineación de un equipo con estadísticas públicas o si es menor de
     * edad (404).
     */
    EstadisticasTemporadaJugadorDTO estadisticasJugador(Long jugadorId);

    /** Descarta lo calculado en memoria: lo usa la importación del acta de la FFCV para que se vea al momento. */
    void vaciarCache();
}
