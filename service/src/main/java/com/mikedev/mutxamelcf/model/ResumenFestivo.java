package com.mikedev.mutxamelcf.model;

/**
 * Lo que ha hecho crear, editar o borrar un periodo festivo con los entrenamientos de los equipos afectados.
 *
 * @param sesionesBorradas   las generadas por horario sin actividad, que se han quitado
 * @param sesionesCanceladas las generadas por horario con actividad (falta justificada, lista revisada…), canceladas
 *                           con el motivo "Festivo: nombre"
 * @param equiposAvisados    equipos a cuyos jugadores y familias se ha avisado (una vez por equipo)
 * @param sesionesRegeneradas las que se han vuelto a crear al quedar libres unas fechas
 */
public record ResumenFestivo(int sesionesBorradas, int sesionesCanceladas, int equiposAvisados,
        int sesionesRegeneradas) {

    public static final ResumenFestivo VACIO = new ResumenFestivo(0, 0, 0, 0);

    public ResumenFestivo mas(ResumenFestivo otro) {
        return new ResumenFestivo(sesionesBorradas + otro.sesionesBorradas, sesionesCanceladas + otro.sesionesCanceladas,
                equiposAvisados + otro.equiposAvisados, sesionesRegeneradas + otro.sesionesRegeneradas);
    }
}
