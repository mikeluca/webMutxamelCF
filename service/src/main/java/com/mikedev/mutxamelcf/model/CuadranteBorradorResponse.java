package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Lo que enseña Panel → Horarios. {@code horarios} es el borrador si lo hay y, si no, lo publicado; {@code publicados}
 * siempre es lo que ve la app. {@code cambios} son los nuevos, modificados y por quitar del borrador.
 */
public record CuadranteBorradorResponse(Long temporadaId, boolean hayBorrador, boolean borradorDeOtraTemporada, int cambios,
        String ultimoUsuario, String ultimoCambio, List<HorarioBorradorFila> horarios,
        List<HorarioBorradorFila> publicados, List<EquipoSinHorarioResponse> equiposSinHorario, List<String> lugares) {
}
