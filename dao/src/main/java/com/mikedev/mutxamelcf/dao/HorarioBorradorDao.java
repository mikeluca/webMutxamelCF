package com.mikedev.mutxamelcf.dao;

import java.sql.Timestamp;
import java.util.List;

import com.mikedev.mutxamelcf.model.HorarioBorrador;

/** El borrador de horarios del panel (HORARIOS_BORRADOR): nada de esto llega a la app hasta cargarlo. */
public interface HorarioBorradorDao {

    List<HorarioBorrador> obtenerPorTemporada(Long temporadaId);

    HorarioBorrador obtenerPorId(Long id);

    /** La fila del borrador que copia ese horario publicado, o nulo. */
    HorarioBorrador obtenerPorHorarioId(Long horarioId);

    HorarioBorrador crear(HorarioBorrador fila);

    void actualizar(HorarioBorrador fila);

    void eliminar(Long id);

    /** Vacía el borrador de la temporada. Devuelve las filas borradas. */
    int eliminarPorTemporada(Long temporadaId);

    /** Vacía todo el borrador, de la temporada que sea. Devuelve las filas borradas. */
    int eliminarTodos();

    /** Filas del borrador que no son de esa temporada (un borrador que quedó de otra temporada). */
    int contarDeOtrasTemporadas(Long temporadaId);

    /**
     * Copia al borrador todos los horarios publicados de la temporada (activos e inactivos) con su HORARIO_ID y
     * BASE_FECHA_ACTUALIZACION = su FECHA_ACTUALIZACION. Devuelve las filas copiadas.
     */
    int copiarPublicados(Long temporadaId, String usuarioPanel, Timestamp ahora);
}
