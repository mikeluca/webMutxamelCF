package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Panel del fin de semana para coordinación. {@code desde} y {@code hasta} son el
 * viernes y el lunes del fin de semana de referencia (de viernes a lunes).
 */
public record FinDeSemanaResponse(
        LocalDate desde,
        LocalDate hasta,
        List<PartidoSinConvocatoria> sinConvocatoria,
        List<ResultadoPendiente> resultadosPendientes,
        List<Descanso> descansan,
        List<SinPartido> sinPartido,
        Resumen resumen,
        List<PartidoSuspendido> suspendidos) {

    /** Sin partidos suspendidos (los usos anteriores). */
    public FinDeSemanaResponse(LocalDate desde, LocalDate hasta, List<PartidoSinConvocatoria> sinConvocatoria,
            List<ResultadoPendiente> resultadosPendientes, List<Descanso> descansan, List<SinPartido> sinPartido,
            Resumen resumen) {
        this(desde, hasta, sinConvocatoria, resultadosPendientes, descansan, sinPartido, resumen, List.of());
    }

    /**
     * Un partido suspendido del fin de semana: no pide convocatoria ni resultado hasta que tenga nueva fecha.
     * {@code motivo} es null si no se indico.
     */
    public record PartidoSuspendido(
            Long equipoId, String equipo, Long partidoId, String rival, LocalDate dia, String hora, boolean local,
            String motivo) {
    }

    public record PartidoSinConvocatoria(
            Long equipoId, String equipo, Long partidoId, String rival, LocalDate dia, String hora, boolean local) {
    }

    public record ResultadoPendiente(
            Long equipoId, String equipo, Long partidoId, String rival, LocalDate dia, String hora,
            int diasDeRetraso) {
    }

    /**
     * {@code rivalRetirado}: el equipo descansa porque su rival se ha retirado (el partido no se juega); {@code rival}
     * es entonces el nombre del rival sin el "(Retirado)". En los descansos de la FFCV: false y null.
     */
    public record Descanso(Long equipoId, String equipo, Integer jornada, boolean rivalRetirado, String rival) {

        public Descanso(Long equipoId, String equipo, Integer jornada) {
            this(equipoId, equipo, jornada, false, null);
        }
    }

    public record SinPartido(Long equipoId, String equipo) {
    }

    /** {@code ultimaImportacionFfcv} es null si no se puede saber. */
    public record Resumen(
            int sinConvocatoria, int resultadosPendientes, int descansan, int sinPartido,
            LocalDateTime ultimaImportacionFfcv) {
    }
}
