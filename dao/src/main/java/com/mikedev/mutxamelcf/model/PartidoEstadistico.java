package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/**
 * Un partido de los que cuentan en las estadísticas públicas (ver docs/estadisticas-publicas.md): del equipo, no
 * cancelado, sin rival retirado, de LIGA o COPA y con resultado.
 */
public record PartidoEstadistico(
        Long id, String rival, LocalDate dia, String hora, Integer jornada, boolean local, String tipo,
        int golesFavor, int golesContra) {
}
