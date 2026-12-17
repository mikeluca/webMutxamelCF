package com.mikedev.mutxamelcf.service;

import com.mikedev.mutxamelcf.model.ComparacionBorrador;
import com.mikedev.mutxamelcf.model.CuadranteBorradorResponse;
import com.mikedev.mutxamelcf.model.ResultadoCarga;

/**
 * El borrador de horarios del panel: uno para todo el club, de la temporada activa, compartido por todos los usuarios
 * del panel. Nada de lo que se guarda aquí toca los horarios publicados, los entrenamientos ni los avisos hasta
 * {@link #cargar}. Los errores de validación son IllegalArgumentException (el panel los enseña).
 */
public interface HorarioBorradorService {

    /** Lo que enseña el panel. Con una temporada que no es la activa (o sin borrador), lo publicado. */
    CuadranteBorradorResponse cuadrante(Long temporadaId);

    /**
     * Guarda un horario en el borrador. Identifica la fila con {@code borradorId} o, si el panel aún no tenía borrador,
     * con {@code horarioId} (el publicado); sin ninguno de los dos es un horario nuevo. El primer cambio copia antes
     * todos los horarios publicados de la temporada activa.
     */
    void guardar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId, Long equipoId, Integer diaSemana,
            String hora, String horaFin, String lugar,
            String observaciones, String zona, boolean activo);

    /** Sin zona. */
    default void guardar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId, Long equipoId,
            Integer diaSemana, String hora, String horaFin, String lugar, String observaciones, boolean activo) {
        guardar(usuarioPanel, temporadaId, borradorId, horarioId, equipoId, diaSemana, hora, horaFin, lugar,
                observaciones, null, activo);
    }

    /** Sin observaciones ni zona. */
    default void guardar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId, Long equipoId,
            Integer diaSemana, String hora, String horaFin, String lugar, boolean activo) {
        guardar(usuarioPanel, temporadaId, borradorId, horarioId, equipoId, diaSemana, hora, horaFin, lugar, null, null,
                activo);
    }

    /** Marca la fila como «se quitará» o, si es nueva del borrador, la elimina. */
    void borrar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId);

    /** Deshace el «se quitará» de una fila. */
    void recuperar(String usuarioPanel, Long temporadaId, Long borradorId);

    /** Vacía el borrador. Devuelve las filas borradas. */
    int descartar(String usuarioPanel);

    /** El borrador frente a lo publicado. */
    ComparacionBorrador comparar();

    /**
     * Aplica el borrador a los horarios publicados con las mismas reglas que la app (sesiones, un aviso por equipo) y
     * lo vacía, todo en una transacción. Con cambios hechos en la app mientras tanto exige {@code sustituirCambiadosEnApp}.
     */
    ResultadoCarga cargar(String usuarioPanel, boolean sustituirCambiadosEnApp);
}
