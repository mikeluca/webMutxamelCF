package com.mikedev.mutxamelcf.model;

/** El horario guardado (nulo al borrar) y lo que ha pasado con sus entrenamientos; lo usa el panel para el mensaje. */
public record HorarioOperacionResponse(HorarioEntrenamientoResponse horario, ResumenHorario resumen) {
}
