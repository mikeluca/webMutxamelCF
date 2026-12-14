package com.mikedev.mutxamelcf.dao;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.mikedev.mutxamelcf.model.AlineacionPartido;
import com.mikedev.mutxamelcf.model.EstadisticaPartidoJugador;
import com.mikedev.mutxamelcf.model.JugadorEstadistico;
import com.mikedev.mutxamelcf.model.PartidoEstadistico;

/**
 * Lecturas para las estadísticas públicas de la temporada. Cada método es una sola consulta para todos los partidos
 * (nunca una por partido ni por jugador).
 */
public interface EstadisticasPublicasDao {

    /**
     * Los partidos que cuentan, por fecha: del equipo, con DIA entre las fechas (inclusivas), no cancelados, sin rival
     * retirado ({@code RivalRetirado}), de TIPO LIGA o COPA y con resultado (GOLES_FAVOR y GOLES_CONTRA informados).
     */
    List<PartidoEstadistico> partidos(Long equipoId, LocalDate desde, LocalDate hasta);

    /** La alineación guardada de esos partidos. */
    List<AlineacionPartido> alineaciones(Collection<Long> partidoIds);

    /** Las estadísticas guardadas de esos partidos (las mismas que usan las estadísticas privadas). */
    List<EstadisticaPartidoJugador> estadisticas(Collection<Long> partidoIds);

    /** Dorsal (de la temporada), posición, año de nacimiento y equipo de esos jugadores. */
    List<JugadorEstadistico> jugadores(Collection<Long> jugadorIds, Long temporadaId);
}
