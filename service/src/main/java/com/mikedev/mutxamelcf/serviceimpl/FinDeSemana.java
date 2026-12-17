package com.mikedev.mutxamelcf.serviceimpl;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/**
 * La definición única del fin de semana del club: de VIERNES a LUNES (hay partidos que se juegan el viernes o el lunes).
 * Se identifica por su viernes. Ninguna otra clase calcula el fin de semana por su cuenta.
 */
public final class FinDeSemana {

    /** Los días que hay del viernes al lunes (viernes + 3 = lunes). */
    public static final int DIAS_HASTA_LUNES = 3;

    private FinDeSemana() {
    }

    /**
     * El viernes del fin de semana de referencia de {@code fecha}: de viernes a lunes, el fin de semana en curso (su
     * viernes); de martes a jueves, el próximo.
     */
    public static LocalDate viernes(LocalDate fecha) {

        DayOfWeek dia = fecha.getDayOfWeek();

        return dia == DayOfWeek.TUESDAY || dia == DayOfWeek.WEDNESDAY || dia == DayOfWeek.THURSDAY
                ? fecha.with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
                : fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY));
    }

    /** El lunes que cierra el fin de semana que empieza ese viernes. */
    public static LocalDate lunes(LocalDate viernes) {
        return viernes.plusDays(DIAS_HASTA_LUNES);
    }

    /** true si {@code fecha} cae entre el viernes y el lunes de ese fin de semana (ambos incluidos). */
    public static boolean contiene(LocalDate viernes, LocalDate fecha) {
        return !fecha.isBefore(viernes) && !fecha.isAfter(lunes(viernes));
    }

    /** true si el fin de semana ya ha terminado: {@code hoy} es posterior a su lunes. */
    public static boolean terminado(LocalDate viernes, LocalDate hoy) {
        return hoy.isAfter(lunes(viernes));
    }
}
