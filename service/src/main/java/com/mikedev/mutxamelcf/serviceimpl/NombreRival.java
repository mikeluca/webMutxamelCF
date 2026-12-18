package com.mikedev.mutxamelcf.serviceimpl;

import java.util.regex.Pattern;

/**
 * El nombre de un rival como lo enseña la app: sin las siglas de la entidad (la misma regla que {@code nombreEquipoCorto}
 * de la app). "C.D. Salesianos Alicante" → "Salesianos Alicante"; "Alicante Coty F.C." → "Alicante Coty";
 * {@code C. F. Gata "A"} → {@code Gata "A"}. El propio Mutxamel se deja tal cual.
 */
public final class NombreRival {

    // Dos o más letras sueltas con punto (C.F., C. F., S.A.D.), que no sean el final de una palabra más larga
    private static final Pattern CON_PUNTOS = Pattern.compile("(?<![\\p{L}\\p{N}])(?:\\p{L}\\.\\s*){2,}");

    // Las mismas siglas sin puntos, como palabra aparte y en mayúsculas
    private static final Pattern SIN_PUNTOS = Pattern
            .compile("(?<![\\p{L}\\p{N}.])(?:CDE|SAD|CF|FC|CD|UD|SD|UE|CE|AC)(?![\\p{L}\\p{N}])");

    private static final Pattern ESPACIOS = Pattern.compile("\\s+");
    private static final Pattern SEPARADORES_EXTREMOS = Pattern.compile("^[\\s,\\-–—]+|[\\s,\\-–—]+$");

    private NombreRival() {
    }

    /** El nombre sin siglas; el original si no queda nada o es el propio Mutxamel; "" si es nulo. */
    public static String corto(String nombre) {

        if (nombre == null) {
            return "";
        }

        if (esMutxamel(nombre)) {
            return nombre;
        }

        String corto = CON_PUNTOS.matcher(nombre).replaceAll(" ");
        corto = SIN_PUNTOS.matcher(corto).replaceAll(" ");
        corto = ESPACIOS.matcher(corto).replaceAll(" ");
        corto = SEPARADORES_EXTREMOS.matcher(corto).replaceAll("");

        return corto.isEmpty() ? nombre : corto;
    }

    private static boolean esMutxamel(String nombre) {
        return ESPACIOS.matcher(nombre.toLowerCase(java.util.Locale.ROOT).replace(".", "")).replaceAll(" ").trim()
                .startsWith("mutxamel");
    }
}
