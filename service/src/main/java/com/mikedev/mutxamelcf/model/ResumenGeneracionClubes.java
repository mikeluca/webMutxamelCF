package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Lo que ha hecho "Generar clubes": clubes creados, alias añadidos y partidos enlazados.
 * {@code clubesConRetirado} son los clubes sin escudo cuyo nombre lleva "RETIRADO" (se crearon antes de ignorar ese
 * sufijo): no se borra nada, se avisa para unirlos a mano con "Unir".
 */
public record ResumenGeneracionClubes(int clubesCreados, int aliasAnadidos, int partidosEnlazados,
        List<String> clubesConRetirado) {

    public ResumenGeneracionClubes(int clubesCreados, int aliasAnadidos, int partidosEnlazados) {
        this(clubesCreados, aliasAnadidos, partidosEnlazados, List.of());
    }
}
