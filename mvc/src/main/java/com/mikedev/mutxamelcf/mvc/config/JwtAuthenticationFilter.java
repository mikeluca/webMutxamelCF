package com.mikedev.mutxamelcf.mvc.config;

import com.mikedev.mutxamelcf.model.RolApp;
import com.mikedev.mutxamelcf.model.UsuarioApp;
import com.mikedev.mutxamelcf.service.JwtService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /*
     * Solo la API de la app móvil usa JWT: la web de administración
     * se autentica con sesión. Sin esta restricción, este filtro
     * intentaría interpretar el header Authorization en cada
     * petición de la web/admin también.
     */
    private static final RequestMatcher API_APP_MATCHER = PathPatternRequestMatcher.withDefaults()
            .matcher("/api/app/**");

    /*
     * Las plantillas publicas llevan "editable" (el usuario puede editar dorsal y posicion): se calcula si la peticion trae
     * su sesion de la app. Sin Authorization (o con un token invalido) la peticion sigue siendo anonima, como antes.
     */
    private static final RequestMatcher API_PUBLIC_EQUIPOS_MATCHER = PathPatternRequestMatcher.withDefaults()
            .matcher("/api/public/equipos/**");

    /*
     * El registro del token de notificaciones lo hace la app sola (al abrirla y al refrescarse el token de FCM):
     * no es "uso" del usuario, no cuenta para la última vez en la app.
     */
    private static final RequestMatcher API_APP_SEGUNDO_PLANO_MATCHER = PathPatternRequestMatcher.withDefaults()
            .matcher("/api/app/dispositivos");

    private final JwtService jwtService;
    private final UsuarioAppService usuarioAppService;
    private final UltimoAccesoRegistrador ultimoAccesoRegistrador;

    @Autowired
    public JwtAuthenticationFilter(
            JwtService jwtService,
            UsuarioAppService usuarioAppService,
            UltimoAccesoRegistrador ultimoAccesoRegistrador) {

        this.jwtService = jwtService;
        this.usuarioAppService = usuarioAppService;
        this.ultimoAccesoRegistrador = ultimoAccesoRegistrador;
    }

    /** Sin registro del último acceso (tests del filtro que no lo necesitan). */
    public JwtAuthenticationFilter(
            JwtService jwtService,
            UsuarioAppService usuarioAppService) {

        this(jwtService, usuarioAppService, null);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !API_APP_MATCHER.matches(request) && !API_PUBLIC_EQUIPOS_MATCHER.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String authorizationHeader = request.getHeader("Authorization");

        /*
         * Si no existe Authorization o no empieza
         * por Bearer, dejamos continuar la petición.
         */
        if (authorizationHeader == null
                || !authorizationHeader.startsWith("Bearer ")) {

            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(7);

        /*
         * Si el JWT no es válido, no autenticamos
         * al usuario.
         */
        if (!jwtService.esValido(token)) {

            filterChain.doFilter(request, response);
            return;
        }

        try {

            int usuarioId = jwtService.extraerUsuarioId(token);

            /*
             * Si ya existe una autenticación en el contexto,
             * no la sustituimos.
             */
            if (SecurityContextHolder
                    .getContext()
                    .getAuthentication() == null) {

                /*
                 * Comprobamos que el usuario sigue existiendo.
                 */
                UsuarioApp usuario = usuarioAppService.obtenerPorId(usuarioId);

                if (usuario == null || !usuario.isActivo()) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }

                /*
                 * Un token emitido antes del último cambio de contraseña ya no vale
                 * (se compara en segundos: iat no lleva fracción).
                 */
                if (usuario.getFechaCambioPassword() != null
                        && jwtService.extraerEmisionSegundos(token) < usuario.getFechaCambioPassword()
                                .toInstant().getEpochSecond()) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }

                /*
                 * Recuperamos los roles actuales desde Oracle.
                 */
                List<RolApp> roles = usuarioAppService.obtenerRoles(
                        usuarioId);

                List<SimpleGrantedAuthority> authorities = roles.stream()
                        .map(rol -> new SimpleGrantedAuthority(
                                "ROLE_" +
                                        rol.getCodigo()))
                        .toList();

                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        usuarioId,
                        null,
                        authorities);

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request));

                SecurityContextHolder
                        .getContext()
                        .setAuthentication(authentication);

                /*
                 * Petición autenticada de la app: cuenta como "última vez en la app" (con límite de frecuencia,
                 * en segundo plano y sin poder fallar; ver UltimoAccesoRegistrador).
                 */
                if (ultimoAccesoRegistrador != null
                        && API_APP_MATCHER.matches(request)
                        && !API_APP_SEGUNDO_PLANO_MATCHER.matches(request)) {
                    ultimoAccesoRegistrador.registrarUso(usuarioId);
                }
            }

        } catch (Exception e) {

            /*
             * Si el token tiene algún problema,
             * simplemente no autenticamos la petición.
             */
            SecurityContextHolder
                    .clearContext();
        }

        filterChain.doFilter(request, response);
    }
}