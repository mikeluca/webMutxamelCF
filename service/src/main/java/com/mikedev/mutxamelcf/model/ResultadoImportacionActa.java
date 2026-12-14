package com.mikedev.mutxamelcf.model;

import java.util.List;

public record ResultadoImportacionActa(
        Long partidoId,
        String resultado,
        int eventosAnulados,
        int eventosCreados,
        int jugadoresAlineados,
        int estadisticasGuardadas,
        int codigosAsignados,
        List<String> avisos) {
}
