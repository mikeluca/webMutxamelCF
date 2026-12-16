package com.mikedev.mutxamelcf.dao;

import java.util.List;

import com.mikedev.mutxamelcf.model.EquipoDeHorario;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;

public interface HorarioEntrenamientoDao {

    HorarioEntrenamiento crear(HorarioEntrenamiento horario);

    void actualizar(HorarioEntrenamiento horario);

    HorarioEntrenamiento obtenerPorId(Long id);

    List<HorarioEntrenamiento> obtenerActivosPorEquipo(Long equipoId);

    /**
     * Todos los horarios activos de todos los equipos, usado por el job
     * mensual que mantiene la ventana de generación de sesiones.
     */
    List<HorarioEntrenamiento> obtenerTodosActivos();

    /** Todos los horarios de la temporada, activos e inactivos (el cuadrante del club). */
    List<HorarioEntrenamiento> obtenerPorTemporada(Long temporadaId);

    /** Equipos activos en la temporada o con algún horario en ella, en el orden del club (deporte, orden, nombre). */
    List<EquipoDeHorario> obtenerEquiposDeTemporada(Long temporadaId);

    /** Los lugares distintos usados por los horarios de la temporada, ordenados. */
    List<String> obtenerLugaresDeTemporada(Long temporadaId);

    /** Quien tocó por última vez un horario del equipo (nulo si fue el panel o no hay ninguno). */
    Long obtenerUltimoUsuarioQueActualizo(Long equipoId);


}
