package com.mikedev.mutxamelcf.model;

import java.util.List;

/** La lista de temas por fecha y el tema que sale hoy (con el ID del tema que gana), o null si no hay. */
public record TemasAppResponse(List<TemaAppResponse> temas, TemaArranqueActivo activoHoy) {
}
