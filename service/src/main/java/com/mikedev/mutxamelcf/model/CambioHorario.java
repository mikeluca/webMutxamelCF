package com.mikedev.mutxamelcf.model;

/**
 * Un cambio del borrador frente a lo publicado. {@code tipo}: NUEVO, MODIFICADO, BORRADO o CREADO_EN_APP (un horario
 * publicado después de empezar el borrador: no se toca al cargar). {@code antes} es lo publicado ahora, {@code despues}
 * lo que pondrá el borrador. {@code cambiadoEnApp}: el horario publicado se cambió desde la app mientras tanto.
 */
public record CambioHorario(String tipo, Long borradorId, Long horarioId, Long equipoId, String equipoNombre,
        DatosHorario antes, DatosHorario despues, boolean cambiadoEnApp) {

    public static final String NUEVO = "NUEVO";
    public static final String MODIFICADO = "MODIFICADO";
    public static final String BORRADO = "BORRADO";
    public static final String CREADO_EN_APP = "CREADO_EN_APP";
}
