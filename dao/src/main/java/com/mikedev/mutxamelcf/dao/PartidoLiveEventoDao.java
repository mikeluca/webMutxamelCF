package com.mikedev.mutxamelcf.dao;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import com.mikedev.mutxamelcf.model.EventoDirectoResumen;
import com.mikedev.mutxamelcf.model.GolesJugador;
import com.mikedev.mutxamelcf.model.JugadorBasico;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;

public interface PartidoLiveEventoDao {

    /** Inserta el evento (el ID lo genera la base de datos y se devuelve en el propio objeto). */
    PartidoLiveEvento crear(PartidoLiveEvento evento);

    PartidoLiveEvento obtenerPorId(Long id);

    /** Eventos no anulados del partido, del más antiguo al más reciente (empates por ID). */
    List<PartidoLiveEvento> obtenerNoAnuladosPorPartido(Long partidoId);

    /**
     * Eventos no anulados de varios partidos a la vez (una sola consulta), por partido y, dentro de cada uno, del más
     * antiguo al más reciente (FECHA, ID). Para las estadísticas públicas.
     */
    List<PartidoLiveEvento> obtenerNoAnuladosDePartidos(java.util.Collection<Long> partidoIds);

    /** Marca el evento como anulado; devuelve las filas modificadas (0 si ya lo estaba). */
    int anular(Long id, LocalDateTime fechaAnulacion);

    /** Corrige el minuto de un evento no anulado; devuelve las filas modificadas. */
    int actualizarMinuto(Long id, Integer minuto);

    /**
     * Eventos no anulados del partido, en orden, con el autor de cada gol ya unido (una sola consulta, sin una por
     * jugador): lo justo para la portada de la app.
     */
    List<EventoDirectoResumen> obtenerResumenNoAnulados(Long partidoId);

    /** Jugadores (sin foto) con esos ids. */
    List<JugadorBasico> obtenerJugadoresBasicos(Collection<Long> jugadorIds);

    /**
     * Los jugadores con goles (GOLES &gt; 0) en las estadísticas guardadas del partido, de más goles a menos (empates
     * por ID), sin foto y en una sola consulta.
     */
    List<GolesJugador> obtenerGolesEstadisticas(Long partidoId);

    /** Si el jugador figura como goleador en algún evento (anulado o no). */
    boolean existePorJugador(Long jugadorId);
}
