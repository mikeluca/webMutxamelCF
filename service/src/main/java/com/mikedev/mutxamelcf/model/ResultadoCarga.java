package com.mikedev.mutxamelcf.model;

/** Lo que hizo «Cargar en la app»: horarios creados, cambiados y quitados, equipos afectados y sesiones tocadas. */
public record ResultadoCarga(int creados, int cambiados, int quitados, int equipos, ResumenHorario resumen) {
}
