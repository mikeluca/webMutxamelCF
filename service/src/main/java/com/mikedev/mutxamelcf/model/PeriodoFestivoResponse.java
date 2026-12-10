package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.List;

/** Un periodo festivo para la lista y el formulario. {@code dias} cuenta los dos extremos. */
public record PeriodoFestivoResponse(Long id, Long temporadaId, String nombre, LocalDate fechaInicio,
        LocalDate fechaFin, long dias, boolean todoElClub, List<String> categorias) {

    public static PeriodoFestivoResponse de(PeriodoFestivo periodo) {
        return new PeriodoFestivoResponse(periodo.getId(), periodo.getTemporadaId(), periodo.getNombre(),
                periodo.getFechaInicio(), periodo.getFechaFin(), periodo.dias(), periodo.isTodoElClub(),
                List.copyOf(periodo.getCategorias()));
    }
}
