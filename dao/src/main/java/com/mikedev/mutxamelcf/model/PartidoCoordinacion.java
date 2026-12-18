package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/**
 * Un partido con su equipo y si tiene convocatoria, para el panel de coordinación. Los últimos campos (campo, categoría,
 * modalidad, orden del club, club rival y la versión de su escudo, origen, jornada y competición) los usa el cuadrante de
 * partidos en casa del panel de horarios; el resto de usos no los necesita y puede tratarlos como nulos.
 */
public record PartidoCoordinacion(
        Long partidoId,
        Long equipoId,
        String equipo,
        String rival,
        LocalDate dia,
        String hora,
        boolean local,
        boolean cancelado,
        Integer golesFavor,
        String resultado,
        boolean conConvocatoria,
        String campo,
        String categoria,
        String modalidad,
        String ordenEquipo,
        Long clubRivalId,
        Long escudoVersion,
        String origen,
        Integer jornada,
        String competicion) {

    /** Sin los datos del cuadrante de partidos en casa. */
    public PartidoCoordinacion(Long partidoId, Long equipoId, String equipo, String rival, LocalDate dia, String hora,
            boolean local, boolean cancelado, Integer golesFavor, String resultado, boolean conConvocatoria) {
        this(partidoId, equipoId, equipo, rival, dia, hora, local, cancelado, golesFavor, resultado, conConvocatoria,
                null, null, null, null, null, null, null, null, null);
    }

    /** El rival se ha retirado: el partido no se juega (ver {@link RivalRetirado}). */
    public boolean rivalRetirado() {
        return RivalRetirado.es(rival);
    }
}
