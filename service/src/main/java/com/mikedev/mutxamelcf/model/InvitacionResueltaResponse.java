package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Una invitación ya resuelta en la lista de coordinación (docs/api-app-convocatoria-invitados.md).
 *
 * @param estado                AUTORIZADO o RECHAZADO
 * @param convoca               quién invitó (igual que en las pendientes)
 * @param resueltaPor           nombre de quien la resolvió (mismo texto que {@code convoca} si su cuenta no tiene
 *                              nombre)
 * @param fechaCoordinacion     cuándo la resolvió coordinación
 * @param fechaAutorizacion     cuándo quedó autorizada (null si está rechazada)
 * @param motivoRechazo         solo en RECHAZADO
 * @param automatica            se aprobó sola porque invitó un coordinador o un ADMIN_APP
 * @param liberadoPorEntrenador quedó autorizada después de pasar por PENDIENTE_ENTRENADOR
 * @param desestimadoPorFamilia la familia o el jugador la desestimó; el motivo no se envía (solo lo ve el
 *                              entrenador que convocó)
 */
public record InvitacionResueltaResponse(
        Long id,
        Long partidoId,
        Long jugadorId,
        String jugador,
        Long equipoOrigenId,
        String equipoOrigen,
        Long equipoDestinoId,
        String equipoDestino,
        String rival,
        LocalDate fechaPartido,
        String horaPartido,
        String estado,
        Long usuarioInvitaId,
        String convoca,
        LocalDateTime fechaSolicitud,
        Long resueltaPorId,
        String resueltaPor,
        LocalDateTime fechaCoordinacion,
        LocalDateTime fechaAutorizacion,
        String motivoRechazo,
        boolean automatica,
        boolean liberadoPorEntrenador,
        boolean desestimadoPorFamilia) {
}
