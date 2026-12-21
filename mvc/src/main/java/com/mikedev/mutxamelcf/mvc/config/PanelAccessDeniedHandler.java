package com.mikedev.mutxamelcf.mvc.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;

import com.mikedev.mutxamelcf.mvc.controller.PeticionAjax;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Qué se responde a un 403 en el panel (/admin/**). A las peticiones que hace el JavaScript del panel (fetch) se les da
 * un JSON con {@code error} en vez de un "Forbidden" sin explicación:
 * <ul>
 * <li>token CSRF que ya no vale (sesión caducada o panel abierto en otra pestaña): {@code sesionCaducada: true};</li>
 * <li>falta de permisos del rol: «No tienes permiso para hacer esto.»</li>
 * </ul>
 * Las peticiones normales (navegador) se quedan con el 403 de siempre. No toca las reglas de permisos.
 */
public class PanelAccessDeniedHandler implements AccessDeniedHandler {

    static final String MENSAJE_SESION_CADUCADA =
            "La sesión ha caducado o se ha abierto en otra pestaña. Recarga la página (F5) y vuelve a intentarlo.";

    static final String MENSAJE_SIN_PERMISO = "No tienes permiso para hacer esto.";

    private final AccessDeniedHandler porDefecto = new AccessDeniedHandlerImpl();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException excepcion) throws IOException, jakarta.servlet.ServletException {

        if (!request.getRequestURI().startsWith("/admin/") || !PeticionAjax.esAjax(request)) {
            porDefecto.handle(request, response, excepcion);
            return;
        }

        String cuerpo = excepcion instanceof CsrfException
                ? "{\"error\":\"" + PeticionAjax.comillas(MENSAJE_SESION_CADUCADA) + "\",\"sesionCaducada\":true}"
                : "{\"error\":\"" + PeticionAjax.comillas(MENSAJE_SIN_PERMISO) + "\"}";

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(cuerpo);
    }
}
