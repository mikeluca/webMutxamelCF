package com.mikedev.mutxamelcf.dao;

import java.sql.Timestamp;
import java.util.List;

/**
 * Equipos cuyo horario semanal ha cambiado y todavía no han recibido el aviso (HORARIO_AVISOS_PENDIENTES, una fila por
 * equipo). El aviso sale unos minutos después del último cambio, para mandar uno solo con el horario completo.
 */
public interface HorarioAvisoPendienteDao {

    /** Marca el equipo: crea la fila o, si ya estaba, pone FECHA_ULTIMO_CAMBIO = {@code ahora}. */
    void marcar(Long equipoId, Timestamp ahora);

    /** Los equipos cuyo último cambio es anterior a {@code limite}, del más antiguo al más reciente. */
    List<Long> obtenerEquiposConCambioAnteriorA(Timestamp limite);

    void eliminar(Long equipoId);

    /**
     * Borra el registro solo si no ha habido cambios después de {@code limite}: un cambio que llegó mientras se enviaba el
     * aviso deja el registro para que salga otro aviso más tarde.
     */
    void eliminarSiNoHayCambiosPosteriores(Long equipoId, java.sql.Timestamp limite);
}
