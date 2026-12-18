package com.mikedev.mutxamelcf.serviceimpl;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * La columna del bloque «Partidos en casa» (Panel → Horarios) en la que cae un partido, según el campo y la modalidad del
 * equipo. Es la única clasificación: el JavaScript solo pinta lo que le llega.
 *
 * <ul>
 * <li>{@link #F11}: en Els Oms ({@link CampoCartel#esElsOms}) con un equipo de fútbol 11 (campo entero).</li>
 * <li>{@link #F8}: en Els Oms con un equipo de fútbol 8 o fútbol 5 (o sin modalidad), sin distinguir mitad.</li>
 * <li>{@link #SALA}: el pabellón: un campo con «sala» o «pabellón».</li>
 * <li>{@link #HOGAR}: el Hogar Provincial.</li>
 * <li>{@link #OTROS}: cualquier otro campo, o sin campo.</li>
 * </ul>
 */
public enum ColumnaPartidoCasa {

    F11, F8, SALA, HOGAR, OTROS;

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
    private static final Pattern SALA_O_PABELLON = Pattern.compile("sala|pabellon");

    /** La columna de un partido en casa. {@code modalidad} es F11, F8 o F5 (puede ser nula). */
    public static ColumnaPartidoCasa de(String campo, String modalidad) {

        if (campo == null || campo.isBlank()) {
            return OTROS;
        }

        String texto = MARCAS.matcher(Normalizer.normalize(campo.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");

        if (SALA_O_PABELLON.matcher(texto).find()) {
            return SALA;
        }

        if (texto.contains("hogar provincial")) {
            return HOGAR;
        }

        if (CampoCartel.esElsOms(campo)) {
            return "F11".equals(modalidad) ? F11 : F8;
        }

        return OTROS;
    }
}
