package com.mikedev.mutxamelcf.model;

import java.util.List;

/** Los cambios del borrador de un equipo. */
public record CambiosDeEquipo(Long equipoId, String equipoNombre, String categoria, List<CambioHorario> cambios) {
}
