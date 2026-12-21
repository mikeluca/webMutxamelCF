package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/** El tema de arranque activo en una fecha y el periodo festivo que lo trae. */
public record TemaArranqueActivo(TemaArranque tema, String nombrePeriodo, LocalDate fechaInicio, LocalDate fechaFin) {
}
