package com.mikedev.mutxamelcf.service;

import java.util.List;

import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoResponse;
import com.mikedev.mutxamelcf.model.HorarioOperacionResponse;

/**
 * Horarios semanales de entrenamiento. Crear, editar y borrar: coordinadores y ADMIN_APP desde la app, y el panel web
 * (SUPER y ADMIN, ya autorizados por la seguridad web) con su usuario en {@code usuarioPanel} y {@code usuarioAppId} nulo.
 *
 * Cada cambio mantiene las sesiones ya generadas y marca al equipo para el aviso de "horario cambiado", que sale unos
 * minutos después (AvisosCambioHorario).
 */
public interface HorarioEntrenamientoService {

    /** Crea un horario recurrente y genera de inmediato sus sesiones hasta hoy + 2 meses. */
    HorarioEntrenamientoResponse crear(Long usuarioAppId, HorarioEntrenamientoCrearRequest request);

    /** Igual, para la app o para el panel; devuelve también lo que ha pasado con los entrenamientos. */
    HorarioOperacionResponse crear(Long usuarioAppId, String usuarioPanel, HorarioEntrenamientoCrearRequest request);

    /**
     * Actualiza un horario recurrente.
     * <ul>
     * <li>Cambia el día, se desactiva: las sesiones futuras PROGRAMADA sin actividad se borran y las que la tienen se
     * cancelan; si sigue activo se vuelven a generar para el día nuevo.</li>
     * <li>Cambian la hora, la hora de fin o el lugar (mismo día): se actualizan las sesiones futuras PROGRAMADA que no se
     * hayan editado a mano.</li>
     * </ul>
     * Si el JSON no trae {@code horaFin} se conserva la que tenía (compatibilidad con las apps 1.0.17 y 1.0.18).
     */
    HorarioEntrenamientoResponse actualizar(Long usuarioAppId, Long horarioId,
            HorarioEntrenamientoActualizarRequest request);

    HorarioOperacionResponse actualizar(Long usuarioAppId, String usuarioPanel, Long horarioId,
            HorarioEntrenamientoActualizarRequest request);

    /** Desactiva el horario (ACTIVO = 0, no se borra la fila) y retira sus sesiones futuras PROGRAMADA. */
    void eliminar(Long usuarioAppId, Long horarioId);

    HorarioOperacionResponse eliminar(Long usuarioAppId, String usuarioPanel, Long horarioId);

    List<HorarioEntrenamientoResponse> obtenerActivosPorEquipo(Long usuarioAppId, Long equipoId);

    /** El cuadrante del club para la app: solo coordinadores y ADMIN_APP (SecurityException al resto). */
    CuadranteClubResponse obtenerCuadranteClub(Long usuarioAppId, Long temporadaId);

    /** El cuadrante del club para el panel (ya autorizado). {@code temporadaId} nulo: la activa. */
    CuadranteClubResponse cuadranteClub(Long temporadaId);

    /** Solo coordinadores y ADMIN_APP crean, editan y borran el horario semanal (los entrenadores lo ven en solo lectura). */
    boolean puedeGestionarHorario(Long usuarioAppId);

}
