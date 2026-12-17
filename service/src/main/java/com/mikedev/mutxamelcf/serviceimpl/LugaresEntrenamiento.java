package com.mikedev.mutxamelcf.serviceimpl;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Los lugares de entrenamiento predefinidos (el desplegable del panel y de la app, en este orden). El lugar sigue siendo
 * texto libre ("Otro…"): en base de datos se guarda el texto del lugar.
 */
public final class LugaresEntrenamiento {

    public static final List<String> PREDEFINIDOS = List.of(
            "Polideportivo Mutxamel \"Els Oms\" Fútbol",
            "Polideportivo Mutxamel \"Els Oms\" Fútbol Sala",
            "Hogar Provincial de Alicante");

    /** Los lugares con zonas del campo (hoy solo el campo de fútbol de Els Oms), como los manda la API. */
    public static final List<String> CON_ZONAS = List.of(PREDEFINIDOS.get(0));

    /** Lo que cabe en la columna LUGAR. */
    public static final int MAXIMO = 150;

    private LugaresEntrenamiento() {
    }

    /**
     * El lugar listo para guardar: sin espacios al principio ni al final, {@code null} si está vacío y, si coincide con
     * una opción predefinida sin distinguir mayúsculas, tildes, comillas ni espacios, con el texto exacto de la opción.
     * Lanza IllegalArgumentException (400) si pasa de 150 caracteres.
     */
    public static String normalizar(String lugar) {

        if (lugar == null) {
            return null;
        }

        String limpio = lugar.trim();

        if (limpio.isEmpty()) {
            return null;
        }

        if (limpio.length() > MAXIMO) {
            throw new IllegalArgumentException("El lugar no puede pasar de " + MAXIMO + " caracteres");
        }

        String clave = clave(limpio);

        for (String opcion : PREDEFINIDOS) {
            if (clave(opcion).equals(clave)) {
                return opcion;
            }
        }

        return limpio;
    }

    /** True si el lugar (ya normalizado o no) es uno de los que tienen zonas del campo. */
    public static boolean tieneZonas(String lugar) {
        return lugar != null && CON_ZONAS.contains(normalizar(lugar));
    }

    /** Minúsculas, sin tildes, comillas ni espacios: para comparar. */
    private static String clave(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replaceAll("[\\s\"'“”«»‘’`´]+", "").toLowerCase(Locale.ROOT);
    }
}
