package com.mikedev.mutxamelcf.model;

/** Un equipo con estadísticas públicas (GET /api/public/estadisticas/equipos). */
public record EquipoEstadisticasPublicasDTO(Long equipoId, String nombre) {
}
