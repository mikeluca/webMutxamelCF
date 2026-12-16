package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Reglas de la hora de fin de un entrenamiento (horarios y sesiones): posterior al inicio y como mucho 3 horas. */
final class HorasEntrenamiento {

    static final Duration DURACION_MAXIMA = Duration.ofHours(3);

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private HorasEntrenamiento() {
    }

    /**
     * La hora de fin normalizada a "HH:mm", o {@code null} si no se ha indicado. Lanza IllegalArgumentException (400)
     * si no es una hora, no es posterior a la de inicio o el entrenamiento duraría más de 3 horas.
     */
    static String validarFin(String hora, String horaFin) {

        if (horaFin == null || horaFin.isBlank()) {
            return null;
        }

        LocalTime fin = HoraTexto.leer(horaFin);

        if (fin == null) {
            throw new IllegalArgumentException("La hora de fin no es válida (usa el formato HH:mm)");
        }

        LocalTime inicio = HoraTexto.leer(hora);

        if (inicio == null) {
            throw new IllegalArgumentException("Para indicar la hora de fin hace falta una hora de inicio válida");
        }

        if (!fin.isAfter(inicio)) {
            throw new IllegalArgumentException("La hora de fin tiene que ser posterior a la de inicio");
        }

        if (Duration.between(inicio, fin).compareTo(DURACION_MAXIMA) > 0) {
            throw new IllegalArgumentException("El entrenamiento no puede durar más de 3 horas");
        }

        return HH_MM.format(fin);
    }

    /** True si {@code horaFin} (nula o no) es válida con esa hora de inicio. */
    static boolean finValido(String hora, String horaFin) {

        try {
            validarFin(hora, horaFin);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Las dos horas son iguales, tratando nulo y vacío como lo mismo. */
    static boolean iguales(String a, String b) {

        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();

        return x.equals(y);
    }
}
