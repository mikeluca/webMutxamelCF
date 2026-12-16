package com.mikedev.mutxamelcf.mvc.config;

import java.io.IOException;
import java.net.URI;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tras el login del panel: si había una URL guardada a la que el rol tiene acceso, va a esa; si no, a la pantalla de
 * entrada de su rol (SUPER y ADMIN a /admin/admin, OFICINA a /admin/pagos).
 */
public class PanelAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final RequestCache requestCache = new HttpSessionRequestCache();

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        String destino = request.getContextPath() + PermisosPanel.pantallaEntrada(authentication.getAuthorities());

        SavedRequest guardada = requestCache.getRequest(request, response);
        if (guardada != null) {
            requestCache.removeRequest(request, response);
            String url = guardada.getRedirectUrl();
            String ruta = rutaSinContexto(url, request.getContextPath());
            if ("GET".equalsIgnoreCase(guardada.getMethod()) && ruta != null
                    && PermisosPanel.permite(ruta, authentication.getAuthorities())) {
                destino = url;
            }
        }
        response.sendRedirect(destino);
    }

    private static String rutaSinContexto(String url, String contexto) {
        try {
            String path = URI.create(url).getPath();
            if (path == null) {
                return null;
            }
            return contexto != null && !contexto.isEmpty() && path.startsWith(contexto)
                    ? path.substring(contexto.length())
                    : path;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
