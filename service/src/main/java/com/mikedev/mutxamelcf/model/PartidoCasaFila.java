package com.mikedev.mutxamelcf.model;

/**
 * Un partido en casa del fin de semana tal como lo pinta el bloque «Partidos en casa» de Panel → Horarios.
 * {@code dia} es la fecha ISO (yyyy-MM-dd) y {@code diaSemana} va de 1 (lunes) a 7 (domingo); {@code hora} es HH:mm o nula si
 * el partido no tiene hora. {@code columna} es el nombre de {@code ColumnaPartidoCasa}: F11, F8, SALA, HOGAR u OTROS.
 * {@code rival} ya va sin siglas (como en la app) y {@code escudoUrl} es la ruta relativa del escudo, o nula.
 */
public record PartidoCasaFila(
        Long id,
        Long equipoId,
        String equipo,
        String categoria,
        int ordenEquipo,
        String dia,
        int diaSemana,
        String hora,
        String rival,
        String campo,
        String columna,
        String modalidad,
        boolean oficial,
        String competicion,
        Integer jornada,
        String escudoUrl,
        boolean convocatoria) {
}
