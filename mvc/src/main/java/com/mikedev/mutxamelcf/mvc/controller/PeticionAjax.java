package com.mikedev.mutxamelcf.mvc.controller;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Distingue las peticiones que hace el JavaScript del panel (fetch) de las navegaciones normales: las primeras esperan
 * un JSON con {@code error}; las segundas, la página o la redirección de siempre.
 */
public final class PeticionAjax {

    private PeticionAjax() {
    }

    public static boolean esAjax(HttpServletRequest request) {
        if ("XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))) {
            return true;
        }

        if (request.getHeader("X-CSRF-TOKEN") != null) {
            return true;
        }

        String accept = request.getHeader("Accept");

        return accept != null && accept.toLowerCase().contains("json");
    }

    /** Escapa lo mínimo para escribir un texto dentro de un JSON a mano. */
    public static String comillas(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
