package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;

import com.mikedev.mutxamelcf.model.PartidosCasaResponse;

/** Los partidos en casa del fin de semana, para el bloque «Partidos en casa» de Panel → Horarios (solo lectura). */
public interface PartidosCasaService {

    /**
     * Los partidos locales, no cancelados y sin el rival retirado de todos los equipos del club, del fin de semana de
     * {@code fecha} (de viernes a lunes, ver FinDeSemana; por defecto, el de hoy), con su columna ya calculada.
     */
    PartidosCasaResponse partidosEnCasa(LocalDate fecha);
}
