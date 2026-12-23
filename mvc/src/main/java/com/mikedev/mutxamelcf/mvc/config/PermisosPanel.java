package com.mikedev.mutxamelcf.mvc.config;

import java.util.Collection;
import java.util.List;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Qué rol web puede entrar a cada ruta del panel (/admin/**). Es la única fuente de la tabla: la usan SecurityConfig
 * (reglas de acceso) y el manejador de login (para decidir si una URL guardada es accesible). La documentación
 * está en docs/permisos-panel.md.
 *
 * Roles web: SUPER, ADMIN y OFICINA. Las reglas se evalúan en orden y gana la primera que coincide; lo que no esté
 * aquí es solo SUPER (SEC-03), así una pantalla nueva no queda abierta por descuido.
 */
public final class PermisosPanel {

    public static final String SUPER = "SUPER";
    public static final String ADMIN = "ADMIN";
    public static final String OFICINA = "OFICINA";

    public static final String ENTRADA_DEPORTIVA = "/admin/admin";
    public static final String ENTRADA_ECONOMICA = "/admin/pagos";

    /** Patrones (sin contexto) y roles que pueden entrar. */
    public record Regla(String[] patrones, String[] roles) {
    }

    private static final String[] SOLO_SUPER = { SUPER };
    private static final String[] ECONOMICA = { SUPER, OFICINA };
    private static final String[] DEPORTIVA = { SUPER, ADMIN };
    private static final String[] TODOS = { SUPER, ADMIN, OFICINA };

    /** En orden: la primera que coincide manda. */
    public static final List<Regla> REGLAS = List.of(
            // Temporadas económicas (antes que /admin/pagos/**): solo SUPER
            new Regla(new String[] { "/admin/pagos/temporadas/**" }, SOLO_SUPER),

            // Administración Económica y todo lo que usan sus pantallas (AJAX y exportaciones incluidos)
            new Regla(new String[] { "/admin/pagos/**" }, ECONOMICA),

            // Administración Deportiva menos Nueva temporada, Calendario/Resultados con sus importaciones
            // y Equipos FFCV (accesible por URL desde los enlaces de "equipo sin relacionar")
            new Regla(new String[] {
                    "/admin/admin/**",
                    "/admin/jugadores/**",
                    "/admin/familiares/**",
                    "/admin/familiar-jugador/**",
                    "/admin/equipos/**",
                    "/admin/cuerpo-tecnico/**",
                    "/admin/reparto/**",
                    "/admin/historial/**",
                    "/admin/categorias-edad/**",
                    "/admin/festivos/**",
                    "/admin/horarios/**",
                    "/admin/calendario-resultados/**",
                    "/admin/ffcv/**",
                    "/admin/equipos-ffcv/**" }, DEPORTIVA),

            // Noticias y la entrada /admin (que redirige a la pantalla de cada rol): los tres roles
            new Regla(new String[] { "/admin", "/admin/noticias/**" }, TODOS),

            // Nueva temporada y Administración General (Usuarios App, Solicitudes de familia, Escudos de rivales,
            // Fondos de carteles, Equipajes, Juego Mutxigol, Temas): solo SUPER. Ya lo cubre el resto de /admin/**, pero se
            // deja explícito.
            new Regla(new String[] {
                    "/admin/nueva-temporada/**",
                    "/admin/usuarios-app/**",
                    "/admin/solicitudes-familia/**",
                    "/admin/escudos-rivales/**",
                    "/admin/fondos-carteles/**",
                    "/admin/equipajes/**",
                    "/admin/juego-mutxigol/**",
                    "/admin/temas/**" }, SOLO_SUPER),

            // SEC-03: por defecto, solo SUPER
            new Regla(new String[] { "/admin/**" }, SOLO_SUPER));

    private static final PathPatternParser PARSER = PathPatternParser.defaultInstance;

    private PermisosPanel() {
    }

    /** Añade a la cadena de autorización las reglas de /admin/** de {@link #REGLAS}, en orden. */
    public static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry reglasAdmin(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry registry) {
        for (Regla regla : REGLAS) {
            registry.requestMatchers(regla.patrones()).hasAnyRole(regla.roles());
        }
        return registry;
    }

    /** Pantalla a la que va cada rol al entrar al panel. */
    public static String pantallaEntrada(Collection<? extends GrantedAuthority> authorities) {
        if (tieneRol(authorities, SUPER) || tieneRol(authorities, ADMIN)) {
            return ENTRADA_DEPORTIVA;
        }
        if (tieneRol(authorities, OFICINA)) {
            return ENTRADA_ECONOMICA;
        }
        return ENTRADA_DEPORTIVA;
    }

    /** True si algún rol de authorities puede entrar a esa ruta (sin contexto) según {@link #REGLAS}. */
    public static boolean permite(String ruta, Collection<? extends GrantedAuthority> authorities) {
        if (ruta == null || !(ruta.equals("/admin") || ruta.startsWith("/admin/"))) {
            return false;
        }
        var path = org.springframework.http.server.PathContainer.parsePath(ruta);
        for (Regla regla : REGLAS) {
            for (String patron : regla.patrones()) {
                PathPattern pattern = PARSER.parse(patron);
                if (pattern.matches(path)) {
                    for (String rol : regla.roles()) {
                        if (tieneRol(authorities, rol)) {
                            return true;
                        }
                    }
                    return false;
                }
            }
        }
        return false;
    }

    private static boolean tieneRol(Collection<? extends GrantedAuthority> authorities, String rol) {
        return authorities != null && authorities.stream().anyMatch(a -> ("ROLE_" + rol).equals(a.getAuthority()));
    }
}
