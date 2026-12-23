package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;

import com.mikedev.mutxamelcf.model.Partido;

/**
 * Los partidos suspendidos: se jugaran otro dia (no es lo mismo que cancelar) y mientras tanto no se pide resultado ni
 * convocatoria. Este servicio es el unico sitio que marca y quita la suspension, tambien cuando se quita sola.
 */
public interface SuspensionPartidoService {

    int LONGITUD_MAXIMA_MOTIVO = 200;

    /**
     * Marca el partido como suspendido desde la app. Mismo permiso que para poner el resultado.
     *
     * @param motivo opcional (maximo 200 caracteres; los espacios se limpian y vacio es null)
     * @param avisar true para avisar al equipo (jugadores, familias y cuerpo tecnico) y a los invitados autorizados
     * @throws SecurityException si el usuario no puede gestionar el equipo
     * @throws IllegalArgumentException (400) si esta cancelado, el rival se ha retirado o ya tiene resultado
     */
    Partido suspender(Long usuarioAppId, Long partidoId, String motivo, boolean avisar);

    /** Quita la suspension a mano desde la app. */
    Partido quitarSuspension(Long usuarioAppId, Long partidoId);

    /** Como {@link #suspender}, desde el panel (admin y super: ya autorizados por el filtro /admin/**). */
    Partido suspenderComoAdmin(Long partidoId, String motivo, boolean avisar);

    /** Como {@link #quitarSuspension}, desde el panel. */
    Partido quitarSuspensionComoAdmin(Long partidoId);

    /**
     * Se llama despues de guardar cualquier cambio de un partido (formulario de la app, panel, fichero de la FFCV):
     * si estaba suspendido y ha cambiado el dia o ahora tiene resultado, deja de estarlo.
     * <ul>
     * <li>Cambio de dia: los eventos de un directo a medias quedan anulados (como al importar un acta), se recalculan
     * las estadisticas y el recordatorio de resultado vuelve a poder enviarse.</li>
     * <li>Resultado: se quita la suspension y, si habia un directo empezado sin FINAL, sus eventos quedan anulados (no
     * se borran) y se vacia la cache de estadisticas publicas; no se tocan el aviso de resultado ni las estadisticas
     * de los jugadores.</li>
     * </ul>
     * Cambiar la hora, el campo o el rival no la quita. El {@code partido} recibido se deja con suspendido = false.
     *
     * @param diaAntes dia del partido antes del cambio (null si no se conoce)
     * @param diaAhora dia del partido despues del cambio
     * @param tieneResultado true si el partido ya tiene resultado por cualquier via
     * @return true si el partido ha dejado de estar suspendido
     */
    boolean reactivarSiProcede(Partido partido, LocalDate diaAntes, LocalDate diaAhora, boolean tieneResultado);
}
