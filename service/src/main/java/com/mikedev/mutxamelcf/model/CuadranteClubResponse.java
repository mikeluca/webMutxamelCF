package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Los horarios de todo el club en una temporada: todos (activos e inactivos), los equipos activos que no tienen ninguno
 * activo y los lugares ya usados (para proponerlos al escribir).
 */
public record CuadranteClubResponse(Long temporadaId, List<HorarioClubResponse> horarios,
        List<EquipoSinHorarioResponse> equiposSinHorario, List<String> lugares) {
}
