package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Los partidos en casa de un fin de semana (de viernes a lunes) para Panel → Horarios. Las fechas van en ISO
 * (yyyy-MM-dd): {@code viernes} identifica el fin de semana ({@code ?fs=}), {@code sabado} y {@code domingo} son los dos
 * días fijos del bloque y {@code lunes} cierra el fin de semana.
 */
public record PartidosCasaResponse(String viernes, String sabado, String domingo, String lunes,
        List<PartidoCasaFila> partidos) {
}
