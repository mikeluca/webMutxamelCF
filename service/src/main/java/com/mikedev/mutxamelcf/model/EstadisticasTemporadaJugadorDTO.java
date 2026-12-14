package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.List;

/** Ficha pública de un jugador mayor de edad con estadísticas de la temporada (docs/estadisticas-publicas.md). */
public record EstadisticasTemporadaJugadorDTO(Cabecera jugador, Totales totales, List<PorPartido> porPartido) {

    /**
     * nombre: el de retransmisión si lo tiene (el de la tabla y los líderes). nombreCompleto: nombre y apellidos de
     * JUGADORES con los espacios normalizados, siempre.
     */
    public record Cabecera(Long jugadorId, String nombre, String nombreCompleto, Integer dorsal, String posicion,
            Long equipoId, String equipo, String fotoBase64, boolean invitado) {
    }

    /** minutosCompletos: false si algún partido en que fue convocado no tiene minutos fiables. */
    public record Totales(int convocatorias, int titular, int suplente, int jugados, int minutos, int goles,
            int amarillas, int rojas, boolean minutosCompletos) {
    }

    /**
     * Un partido que cuenta. Sin minutos fiables (minutosConocidos = false): jugo, minutoEntrada, minutoSalida y
     * minutos son null. Si no jugó (no convocado, o suplente sin entrar): jugo = false y minutos = 0.
     */
    public record PorPartido(Long partidoId, Integer jornada, LocalDate fecha, String rival, boolean esLocal,
            String resultado, boolean convocado, boolean titular, Boolean jugo, boolean minutosConocidos,
            Integer minutoEntrada, Integer minutoSalida, Integer minutos, int goles, int amarillas, boolean roja) {
    }
}
