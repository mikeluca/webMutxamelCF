package com.mikedev.mutxamelcf.serviceimpl;

/** Las observaciones de un horario o de una sesión de entrenamiento: texto libre de hasta 500 caracteres. */
public final class ObservacionesEntrenamiento {

    public static final int MAXIMO = 500;

    private ObservacionesEntrenamiento() {
    }

    /** Sin espacios sobrantes; vacío es {@code null}. Más de 500 caracteres es un IllegalArgumentException (400). */
    public static String limpiar(String observaciones) {

        if (observaciones == null) {
            return null;
        }

        String limpio = observaciones.trim();

        if (limpio.isEmpty()) {
            return null;
        }

        if (limpio.length() > MAXIMO) {
            throw new IllegalArgumentException("Las observaciones no pueden pasar de " + MAXIMO + " caracteres");
        }

        return limpio;
    }
}
