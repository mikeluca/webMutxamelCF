package com.mikedev.mutxamelcf.dao;

import java.time.LocalDate;
import java.util.List;

import com.mikedev.mutxamelcf.model.PeriodoFestivo;

public interface PeriodoFestivoDao {

    /** Guarda el periodo y sus categorías (si no es de todo el club). Devuelve el periodo con su ID. */
    PeriodoFestivo crear(PeriodoFestivo periodo);

    /** Actualiza el periodo y sustituye sus categorías. */
    void actualizar(PeriodoFestivo periodo);

    /** Borra el periodo; sus categorías caen en cascada. */
    void eliminar(Long id);

    /** Con sus categorías; null si no existe. */
    PeriodoFestivo obtenerPorId(Long id);

    /** Los de la temporada, por fecha de inicio, con sus categorías. */
    List<PeriodoFestivo> obtenerPorTemporada(Long temporadaId);

    /**
     * Los periodos que tocan algún día entre {@code desde} y {@code hasta} (incluidos) y afectan a ese equipo: de todo el
     * club o de la categoría del equipo. Una sola consulta, no una por día. Sin las categorías cargadas.
     */
    List<PeriodoFestivo> obtenerQueAfectanAEquipo(Long equipoId, LocalDate desde, LocalDate hasta);

    /** Los equipos a los que afecta: todos, o los de esas categorías (EQUIPO.CATEGORIA). */
    List<Long> obtenerEquiposAfectados(boolean todoElClub, List<String> categorias);
}
