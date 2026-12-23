package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Lo que el panel enseña antes de importar un acta de la FFCV: no se ha guardado nada. {@code acta} vuelve al servidor
 * al confirmar (el archivo no se guarda) y se vuelve a comprobar entera.
 *
 * @param partido    el partido emparejado; null si no se ha encontrado (entonces salen {@code candidatos})
 * @param candidatos partidos de los equipos con acta de ±7 días, para elegir uno
 * @param nuestroLado LOCAL o VISITANTE; null si el Mutxamel no juega este acta
 * @param puedeMarcarSuspendido true si el acta figura como suspendida y el partido emparejado se puede marcar como
 *                             suspendido (POST /admin/calendario-resultados/{id}/suspender); el acta no se importa
 */
public record PrevisualizacionActa(
        ActaFfcv acta,
        PartidoActa partido,
        List<PartidoActa> candidatos,
        String nuestroLado,
        String equipoNuestro,
        String rival,
        String resultadoActa,
        List<JugadorActaVista> jugadores,
        List<OpcionJugador> opciones,
        List<EventoActaVista> cronologia,
        Diferencias diferencias,
        List<String> avisos,
        List<String> errores,
        boolean puedeConfirmar,
        boolean puedeMarcarSuspendido) {

    /** Sin la opcion de suspender (los usos anteriores). */
    public PrevisualizacionActa(ActaFfcv acta, PartidoActa partido, List<PartidoActa> candidatos, String nuestroLado,
            String equipoNuestro, String rival, String resultadoActa, List<JugadorActaVista> jugadores,
            List<OpcionJugador> opciones, List<EventoActaVista> cronologia, Diferencias diferencias,
            List<String> avisos, List<String> errores, boolean puedeConfirmar) {
        this(acta, partido, candidatos, nuestroLado, equipoNuestro, rival, resultadoActa, jugadores, opciones,
                cronologia, diferencias, avisos, errores, puedeConfirmar, false);
    }

    /** @param tieneDirecto si el partido ya tiene eventos de goles, cambios o tarjetas */
    public record PartidoActa(Long id, String equipo, String rival, String fecha, String hora, Integer jornada,
            String resultadoActual, boolean tieneDirecto) {
    }

    /**
     * Un jugador del acta (de nuestro lado) con su emparejamiento propuesto.
     *
     * @param emparejamiento CODIGO (ya tenía el código de la FFCV), NOMBRE_DORSAL (nombre y dorsal coinciden),
     *                       NOMBRE (solo el nombre) o NINGUNO
     * @param seguro         true si no hace falta revisarlo (por código o por nombre y dorsal)
     */
    public record JugadorActaVista(long codigo, Integer dorsal, String nombre, boolean titular, boolean suplente,
            Long jugadorId, String emparejamiento, boolean seguro) {
    }

    public record OpcionJugador(Long id, String nombre, Integer dorsal, boolean invitado) {
    }

    /**
     * @param tipo     GOL, PENALTI, CAMBIO, AMARILLA, SEGUNDA_AMARILLA o ROJA
     * @param rival    true si es del rival
     * @param seGuarda false si no se puede guardar (cambio del rival, jugador que no está en la base de datos...)
     */
    public record EventoActaVista(int minuto, Integer adicional, String tipo, boolean rival, Integer dorsal,
            String descripcion, boolean seGuarda) {
    }

    /** Lo que cambia respecto a lo que el partido ya tiene (vacío si no tenía directo). */
    public record Diferencias(List<String> seAnularan, List<String> nuevos, List<String> cambiosDeMinuto,
            List<String> alineacion) {
    }
}
