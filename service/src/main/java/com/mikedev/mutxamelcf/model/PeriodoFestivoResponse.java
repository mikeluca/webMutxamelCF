package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Un periodo festivo para la lista y el formulario. {@code dias} cuenta los dos extremos. {@code temaArranque} es el
 * nombre del tema (NAVIDAD…) o null; con {@code soloTema} el periodo no es un festivo, solo lleva el tema.
 */
public record PeriodoFestivoResponse(Long id, Long temporadaId, String nombre, LocalDate fechaInicio,
        LocalDate fechaFin, long dias, boolean todoElClub, List<String> categorias, String temaArranque,
        boolean soloTema) {

    /** Sin tema y como festivo normal. */
    public PeriodoFestivoResponse(Long id, Long temporadaId, String nombre, LocalDate fechaInicio, LocalDate fechaFin,
            long dias, boolean todoElClub, List<String> categorias) {
        this(id, temporadaId, nombre, fechaInicio, fechaFin, dias, todoElClub, categorias, null, false);
    }

    public static PeriodoFestivoResponse de(PeriodoFestivo periodo) {
        return new PeriodoFestivoResponse(periodo.getId(), periodo.getTemporadaId(), periodo.getNombre(),
                periodo.getFechaInicio(), periodo.getFechaFin(), periodo.dias(), periodo.isTodoElClub(),
                List.copyOf(periodo.getCategorias()),
                periodo.getTemaArranque() == null ? null : periodo.getTemaArranque().name(), periodo.isSoloTema());
    }

    /** La etiqueta del tema para pintarla en el panel, o null. */
    public String temaEtiqueta() {
        return temaArranque == null ? null : TemaArranque.valueOf(temaArranque).etiqueta();
    }
}
