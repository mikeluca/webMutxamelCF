package com.mikedev.mutxamelcf.model;

/** El resultado de crear, editar o borrar un periodo festivo. {@code periodo} es null al borrar. */
public record PeriodoFestivoOperacionResponse(PeriodoFestivoResponse periodo, ResumenFestivo resumen) {
}
