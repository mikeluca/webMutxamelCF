package com.mikedev.mutxamelcf.mvc.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Un archivo mayor que el límite de subida (8 MB) falla antes de llegar al controlador. En "Fondos de carteles" se vuelve
 * a la pantalla con un mensaje claro; si la petición la hace el JavaScript del panel, se responde 413 con
 * {@code {"error": "..."}} (con el límite de esa pantalla, no el general) para que el modal lo enseñe; en el resto, el 413
 * de siempre.
 */
@ControllerAdvice
public class SubidaDemasiadoGrandeAdvice {

    private static final long LIMITE_GENERAL_POR_DEFECTO = 8L * 1024 * 1024;

    /** Sin el límite real de la excepción (se usa el de 8 MB por defecto). */
    public Object demasiadoGrande(HttpServletRequest request, RedirectAttributes redirect) {
        return demasiadoGrande(request, null, redirect);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object demasiadoGrande(HttpServletRequest request, MaxUploadSizeExceededException excepcion,
            RedirectAttributes redirect) {

        String uri = request.getRequestURI();

        if (uri.startsWith("/admin/fondos-carteles")) {
            redirect.addFlashAttribute("error", "La imagen pesa más de 5 MB");
            return "redirect:/admin/fondos-carteles";
        }

        if (PeticionAjax.esAjax(request)) {
            long limite = limiteDe(uri, excepcion == null ? -1 : excepcion.getMaxUploadSize());

            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "La imagen pesa demasiado (máximo " + megas(limite) + " MB)."));
        }

        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
    }

    /** El límite de la pantalla si se conoce; si no, el real de {@code max-file-size}. */
    static long limiteDe(String uri, long limiteGeneral) {
        if (uri.startsWith("/admin/jugadores") || uri.startsWith("/admin/cuerpo-tecnico")) {
            return AdminViewSupport.TAMANO_MAXIMO_FOTO;
        }

        if (uri.startsWith("/admin/noticias")) {
            return AdminViewSupport.TAMANO_MAXIMO_IMAGEN_NOTICIA;
        }

        return limiteGeneral > 0 ? limiteGeneral : LIMITE_GENERAL_POR_DEFECTO;
    }

    private static String megas(long bytes) {
        long mb = bytes / (1024 * 1024);

        return mb > 0 ? Long.toString(mb) : "1";
    }
}
