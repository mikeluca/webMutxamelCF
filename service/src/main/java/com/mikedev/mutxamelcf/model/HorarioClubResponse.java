package com.mikedev.mutxamelcf.model;

/** Un horario en el cuadrante del club, con los datos de su equipo. */
public record HorarioClubResponse(Long id, Long equipoId, String equipoNombre, String categoria, int ordenEquipo,
        Integer diaSemana, String hora, String horaFin, String lugar, String observaciones, String zona, boolean activo) {

    /** Sin zona. */
    public HorarioClubResponse(Long id, Long equipoId, String equipoNombre, String categoria, int ordenEquipo,
            Integer diaSemana, String hora, String horaFin, String lugar, String observaciones, boolean activo) {
        this(id, equipoId, equipoNombre, categoria, ordenEquipo, diaSemana, hora, horaFin, lugar, observaciones, null,
                activo);
    }
}
