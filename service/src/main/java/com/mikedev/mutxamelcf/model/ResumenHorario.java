package com.mikedev.mutxamelcf.model;

/** Qué ha pasado con los entrenamientos ya generados al cambiar un horario semanal. */
public record ResumenHorario(int sesionesActualizadas, int sesionesBorradas, int sesionesCanceladas) {

    public static final ResumenHorario NINGUNO = new ResumenHorario(0, 0, 0);
}
