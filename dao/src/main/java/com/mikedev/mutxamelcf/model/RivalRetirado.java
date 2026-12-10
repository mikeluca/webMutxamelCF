package com.mikedev.mutxamelcf.model;

import java.text.Normalizer;
import java.util.Locale;

/**
 * La regla única del rival retirado: si el nombre del rival (PARTIDOS.RIVAL, también el de los partidos importados de la
 * FFCV) contiene "retirado" o "retirada", sin distinguir mayúsculas ni tildes ("C.D. Ejemplo (Retirado)", "RETIRADO"), el
 * rival se ha retirado de la competición y el partido no se va a jugar: no se pide convocatoria ni resultado, no cuenta como
 * próximo partido, no sale en directo ni en las imágenes para redes. El partido se sigue viendo en calendarios y listas.
 *
 * <p>
 * Todos los sitios usan {@link #es(String)} (o {@code Partido.isRivalRetirado()}). Las consultas SQL que filtran para pedir
 * algo usan {@link #SQL_RIVAL_NO_RETIRADO}, que es esta misma regla (para "retirad" no hay tildes que normalizar).
 */
public final class RivalRetirado {

    /** El mensaje de los 400 cuando se intenta convocar, poner el resultado o iniciar el directo de uno de esos partidos. */
    public static final String MENSAJE = "El rival se ha retirado: este partido no se juega.";

    /**
     * Para añadir a un WHERE: el rival no está retirado. {@code {col}} se sustituye por la columna (con su alias), p. ej.
     * {@code P.RIVAL}. Es la misma regla que {@link #es(String)}.
     */
    public static final String SQL_RIVAL_NO_RETIRADO = "({col} IS NULL OR UPPER({col}) NOT LIKE '%RETIRAD%')";

    private RivalRetirado() {
    }

    /** true si el nombre del rival lleva "retirado" o "retirada" (sin distinguir mayúsculas ni tildes). */
    public static boolean es(String rival) {

        if (rival == null || rival.isBlank()) {
            return false;
        }

        String normalizado = Normalizer.normalize(rival, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);

        return normalizado.contains("retirad");
    }

    /** El fragmento SQL para esa columna. */
    public static String sqlNoRetirado(String columna) {
        return SQL_RIVAL_NO_RETIRADO.replace("{col}", columna);
    }
}
