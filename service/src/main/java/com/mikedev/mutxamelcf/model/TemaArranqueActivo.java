package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/** El tema de arranque activo en una fecha y el tema de la app (TEMAS_APP) que lo trae. */
public record TemaArranqueActivo(Long id, TemaArranque tema, String nombre, LocalDate fechaInicio, LocalDate fechaFin) {
}
