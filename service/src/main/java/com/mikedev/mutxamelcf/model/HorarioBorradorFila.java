package com.mikedev.mutxamelcf.model;

/**
 * Un horario tal como lo pinta el cuadrante del panel. {@code borradorId} es nulo si la fila es un horario publicado;
 * {@code horarioId} es nulo si es nuevo del borrador. {@code estado}: SIN_CAMBIOS, NUEVO, MODIFICADO o BORRADO.
 * {@code antes} es lo publicado cuando el borrador lo modifica o lo quita.
 */
public record HorarioBorradorFila(Long borradorId, Long horarioId, Long equipoId, String equipoNombre, String categoria,
        int ordenEquipo, int diaSemana, String hora, String horaFin, String lugar, String observaciones,
        boolean activo, String estado,
        boolean cambiadoEnApp, DatosHorario antes) {

    /** Sin observaciones. */
    public HorarioBorradorFila(Long borradorId, Long horarioId, Long equipoId, String equipoNombre, String categoria,
            int ordenEquipo, int diaSemana, String hora, String horaFin, String lugar, boolean activo, String estado,
            boolean cambiadoEnApp, DatosHorario antes) {
        this(borradorId, horarioId, equipoId, equipoNombre, categoria, ordenEquipo, diaSemana, hora, horaFin, lugar,
                null, activo, estado, cambiadoEnApp, antes);
    }

    public static final String SIN_CAMBIOS = "SIN_CAMBIOS";
    public static final String NUEVO = "NUEVO";
    public static final String MODIFICADO = "MODIFICADO";
    public static final String BORRADO = "BORRADO";
}
