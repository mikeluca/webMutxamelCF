package com.mikedev.mutxamelcf.serviceimpl;

import java.util.List;
import java.util.Locale;

/**
 * La parte del campo de fútbol de Els Oms en la que entrena un equipo. Solo sirve para pintar el cuadrante (no controla
 * coincidencias entre equipos) y solo existe con el lugar {@code Polideportivo Mutxamel "Els Oms" Fútbol}.
 */
public enum ZonaCampo {

    CAMPO_ENTERO("Campo entero"),
    MITAD_1("Mitad 1"),
    MITAD_2("Mitad 2");

    private final String nombre;

    ZonaCampo(String nombre) {
        this.nombre = nombre;
    }

    public String getNombre() {
        return nombre;
    }

    /** Las tres, en orden, como las manda {@code GET /api/app/lugares-entrenamiento}: {@code {codigo, nombre}}. */
    public static List<java.util.Map<String, String>> comoLista() {
        return java.util.Arrays.stream(values())
                .map(z -> java.util.Map.of("codigo", z.name(), "nombre", z.nombre)).toList();
    }

    /**
     * La zona lista para guardar: {@code null} si no se indica o si el [lugar] no tiene zonas (con otro lugar se guarda
     * siempre NULL, aunque llegue una zona); IllegalArgumentException (400) si el código no es uno de los tres.
     */
    public static String normalizar(String zona, String lugar) {

        String limpia = zona == null ? "" : zona.trim();

        if (limpia.isEmpty()) {
            return null;
        }

        try {
            ZonaCampo.valueOf(limpia.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("La zona no es válida: usa CAMPO_ENTERO, MITAD_1 o MITAD_2");
        }

        return LugaresEntrenamiento.tieneZonas(lugar) ? limpia.toUpperCase(Locale.ROOT) : null;
    }
}
