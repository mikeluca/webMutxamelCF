package com.mikedev.mutxamelcf.model;

import java.time.LocalDateTime;

/**
 * Una invitación AUTORIZADA o RECHAZADA con los datos de cómo se resolvió (para la lista de resueltas de
 * coordinación).
 *
 * @param detalle              la invitación, su jugador, su equipo de origen y el partido de destino
 * @param usuarioInvitaFilaId  USUARIO_INVITA_ID tal como lo guarda la fila, sin el de la convocatoria (null en las
 *                             filas antiguas que no lo guardan)
 * @param usuarioCoordinadorId quien la resolvió (USUARIO_COORDINADOR_ID)
 * @param desestimada          la familia o el jugador la desestimó: hay una justificación de ausencia en ese partido
 */
public record InvitacionResuelta(
        InvitacionDetalle detalle,
        Long usuarioInvitaFilaId,
        Long usuarioCoordinadorId,
        LocalDateTime fechaCoordinacion,
        LocalDateTime fechaAutorizacion,
        boolean desestimada) {
}
