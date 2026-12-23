package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Un periodo festivo para la lista y el formulario. {@code dias} cuenta los dos extremos. {@code temaArranque} y
 * {@code soloTema} ya no existen en los festivos (son los Temas de la app) pero siguen en la respuesta, siempre
 * {@code null} y {@code false}, para que la app 1.0.19 que los lee no falle.
 */
public record PeriodoFestivoResponse(Long id, Long temporadaId, String nombre, LocalDate fechaInicio,
        LocalDate fechaFin, long dias, boolean todoElClub, List<String> categorias, String temaArranque,
        boolean soloTema) {

    public PeriodoFestivoResponse(Long id, Long temporadaId, String nombre, LocalDate fechaInicio, LocalDate fechaFin,
            long dias, boolean todoElClub, List<String> categorias) {
        this(id, temporadaId, nombre, fechaInicio, fechaFin, dias, todoElClub, categorias, null, false);
    }

    public static PeriodoFestivoResponse de(PeriodoFestivo periodo) {
        return new PeriodoFestivoResponse(periodo.getId(), periodo.getTemporadaId(), periodo.getNombre(),
                periodo.getFechaInicio(), periodo.getFechaFin(), periodo.dias(), periodo.isTodoElClub(),
                List.copyOf(periodo.getCategorias()));
    }
}
