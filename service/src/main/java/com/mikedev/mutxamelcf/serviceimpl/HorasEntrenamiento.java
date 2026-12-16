package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Reglas de la hora de fin de un entrenamiento (horarios y sesiones): posterior al inicio y como mucho 3 horas. */
final class HorasEntrenamiento {

    static final Duration DURACION_MAXIMA = Duration.ofHours(3);

    /** Franja del horario semanal (no de las sesiones sueltas ni de editar una sesión): inicio desde las 15:00... */
    static final LocalTime INICIO_MINIMO = LocalTime.of(15, 0);

    /** ... y fin como muy tarde a las 23:00 (el inicio, como muy tarde a las 22:59). */
    static final LocalTime FIN_MAXIMO = LocalTime.of(23, 0);

    static final String MENSAJE_FRANJA = "Los entrenamientos del horario semanal son entre las 15:00 y las 23:00.";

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

    /**
     * Valida el inicio y el fin del horario semanal: fin posterior y como mucho 3 h ({@link #validarFin}) y dentro de la franja
     * 15:00–23:00. Devuelve la hora de fin normalizada, o {@code null}. Solo para el horario semanal.
     */
    static String validarFinSemanal(String hora, String horaFin) {

        String fin = validarFin(hora, horaFin);
        validarFranjaSemanal(hora, fin);

        return fin;
    }

    /** Inicio entre las 15:00 y las 22:59 y fin (si lo hay) como muy tarde a las 23:00; si no, IllegalArgumentException (400). */
    static void validarFranjaSemanal(String hora, String horaFin) {

        LocalTime inicio = HoraTexto.leer(hora);

        if (inicio == null) {
            throw new IllegalArgumentException("La hora no es válida (usa el formato HH:mm)");
        }

        if (inicio.isBefore(INICIO_MINIMO) || !inicio.isBefore(FIN_MAXIMO)) {
            throw new IllegalArgumentException(MENSAJE_FRANJA);
        }

        LocalTime fin = HoraTexto.leer(horaFin);

        if (fin != null && fin.isAfter(FIN_MAXIMO)) {
            throw new IllegalArgumentException(MENSAJE_FRANJA);
        }
    }

    /** True si la hora de fin (nula o no) es válida con ese inicio y además cabe en la franja del horario semanal. */
    static boolean finValidoSemanal(String hora, String horaFin) {

        try {
            validarFinSemanal(hora, horaFin);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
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
