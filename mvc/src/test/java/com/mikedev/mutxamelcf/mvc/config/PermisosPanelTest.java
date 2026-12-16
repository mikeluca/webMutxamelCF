package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.service.EquipoService;
import com.mikedev.mutxamelcf.service.NoticiaService;

/**
 * Permisos del panel por rol (SUPER, ADMIN y OFICINA), con la seguridad real y el menú renderizado.
 * Para los roles con permiso se comprueba que la seguridad deja pasar (no 401/403/login): lo que haga después el
 * controlador contra el esquema H2 mínimo de este perfil no es lo que se prueba aquí.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PermisosPanelTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @MockBean
    private NoticiaService noticiaService;

    @MockBean
    private EquipoService equipoService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private record Ruta(String metodo, String url) {
    }

    private static Ruta rGet(String url) {
        return new Ruta("GET", url);
    }

    private static Ruta rPost(String url) {
        return new Ruta("POST", url);
    }

    private static Ruta rDelete(String url) {
        return new Ruta("DELETE", url);
    }

    private static final Set<String> SOLO_SUPER = Set.of("SUPER");
    private static final Set<String> ECONOMICA = Set.of("SUPER", "OFICINA");
    private static final Set<String> DEPORTIVA = Set.of("SUPER", "ADMIN");
    private static final Set<String> TODOS = Set.of("SUPER", "ADMIN", "OFICINA");

    private static final List<String> ROLES = List.of("SUPER", "ADMIN", "OFICINA");

    /** Cada fila de la tabla: la ruta principal y al menos una acción (POST, AJAX, exportación). */
    private static List<Object[]> tabla() {
        return List.of(
                new Object[] { DEPORTIVA, List.of(rGet("/admin/admin"), rGet("/admin/jugadores"),
                        rPost("/admin/jugadores/baja/1"), rPost("/admin/jugadores/borrar-multiple"),
                        rGet("/admin/jugadores/todos-json"), rGet("/admin/familiares"), rGet("/admin/familiares/todos"),
                        rPost("/admin/familiares/borrar/1"), rPost("/admin/familiar-jugador/asignar"),
                        rGet("/admin/equipos"), rPost("/admin/equipos/guardar"), rPost("/admin/equipos/borrar/1"),
                        rGet("/admin/cuerpo-tecnico"), rPost("/admin/cuerpo-tecnico/guardar"),
                        rPost("/admin/cuerpo-tecnico/fusionar"), rPost("/admin/cuerpo-tecnico/fusionar/resumen"),
                        rGet("/admin/reparto"), rPost("/admin/reparto/asignar"), rGet("/admin/historial"),
                        rGet("/admin/categorias-edad"), rPost("/admin/categorias-edad/guardar"),
                        rGet("/admin/festivos"), rPost("/admin/festivos/borrar"),
                        rGet("/admin/horarios"), rPost("/admin/horarios/guardar"), rPost("/admin/horarios/borrar")) },
                new Object[] { SOLO_SUPER,
                        List.of(rGet("/admin/nueva-temporada"), rPost("/admin/nueva-temporada/generar"),
                                rPost("/admin/nueva-temporada/cerrar")) },
                new Object[] { ECONOMICA, List.of(rGet("/admin/pagos"), rGet("/admin/pagos/asignar-cuotas"),
                        rGet("/admin/pagos/conceptos"), rPost("/admin/pagos/conceptos/guardar"),
                        rPost("/admin/pagos/cuotas/borrar"), rPost("/admin/pagos/registrar-ajax"),
                        rPost("/admin/pagos/editar-ajax"), rGet("/admin/pagos/morosidad"),
                        rGet("/admin/pagos/morosidad/exportar"), rPost("/admin/pagos/morosidad/cobrar"),
                        rGet("/admin/pagos/api/cuota/1"), rDelete("/admin/pagos/api/1")) },
                new Object[] { SOLO_SUPER, List.of(rGet("/admin/pagos/temporadas"),
                        rPost("/admin/pagos/temporadas/guardar"), rPost("/admin/pagos/temporadas/borrar")) },
                new Object[] { DEPORTIVA, List.of(rGet("/admin/calendario-resultados"),
                        rPost("/admin/calendario-resultados/crear"), rPost("/admin/calendario-resultados/1/eliminar"),
                        rGet("/admin/calendario-resultados/1/resumen-borrado"), rPost("/admin/ffcv/previsualizar"),
                        rPost("/admin/ffcv/confirmar"), rPost("/admin/ffcv/clasificaciones/confirmar"),
                        rPost("/admin/ffcv/veteranos/previsualizar"), rPost("/admin/ffcv/acta/partido")) },
                new Object[] { TODOS, List.of(rGet("/admin/noticias"), rPost("/admin/noticias/guardar"),
                        rPost("/admin/noticias/borrar/1")) },
                new Object[] { SOLO_SUPER, List.of(rGet("/admin/usuarios-app"), rPost("/admin/usuarios-app/invitar"),
                        rGet("/admin/solicitudes-familia"), rPost("/admin/solicitudes-familia/hijos/1/aprobar"),
                        rGet("/admin/escudos-rivales"), rPost("/admin/escudos-rivales/generar"),
                        rGet("/admin/fondos-carteles"), rPost("/admin/fondos-carteles/PRIMER_EQUIPO/restaurar"),
                        rGet("/admin/equipajes"), rPost("/admin/equipajes/guardar"), rGet("/admin/juego-mutxigol"),
                        rPost("/admin/juego-mutxigol/1/alias")) },
                // Equipos FFCV: no sale en el menú de ADMIN, pero entra por URL
                new Object[] { DEPORTIVA, List.of(rGet("/admin/equipos-ffcv"), rPost("/admin/equipos-ffcv/crear"),
                        rPost("/admin/equipos-ffcv/1/eliminar")) });
    }

    /** Estado HTTP; si el controlador falla después de pasar la seguridad, cuenta como "dejó pasar" (200). */
    private int estado(Ruta ruta, String rol) {
        MockHttpServletRequestBuilder peticion = switch (ruta.metodo()) {
        case "POST" -> post(ruta.url()).with(csrf());
        case "DELETE" -> delete(ruta.url()).with(csrf());
        default -> get(ruta.url());
        };
        try {
            return mockMvc.perform(peticion.with(user("u").roles(rol))).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            return 200;
        }
    }

    @Test
    void cadaFilaDeLaTablaDejaPasarASusRolesYDa403AlResto() {
        for (Object[] fila : tabla()) {
            @SuppressWarnings("unchecked")
            Set<String> permitidos = (Set<String>) fila[0];
            @SuppressWarnings("unchecked")
            List<Ruta> rutas = (List<Ruta>) fila[1];
            for (Ruta ruta : rutas) {
                for (String rol : ROLES) {
                    int estado = estado(ruta, rol);
                    if (permitidos.contains(rol)) {
                        assertThat(estado).as("%s %s con %s deja pasar", ruta.metodo(), ruta.url(), rol)
                                .isNotIn(401, 403);
                    } else {
                        assertThat(estado).as("%s %s con %s da 403", ruta.metodo(), ruta.url(), rol).isEqualTo(403);
                    }
                }
            }
        }
    }

    @Test
    void oficina() throws Exception {
        assertThat(estado(rGet("/admin/pagos"), "OFICINA")).isEqualTo(200);
        assertThat(estado(rGet("/admin/pagos/temporadas"), "OFICINA")).isEqualTo(403);
        assertThat(estado(rGet("/admin/noticias"), "OFICINA")).isEqualTo(200);
        assertThat(estado(rGet("/admin/admin"), "OFICINA")).isEqualTo(403);
        assertThat(estado(rGet("/admin/calendario-resultados"), "OFICINA")).isEqualTo(403);
    }

    @Test
    void admin() throws Exception {
        assertThat(estado(rGet("/admin/nueva-temporada"), "ADMIN")).isEqualTo(403);
        assertThat(estado(rGet("/admin/equipos-ffcv"), "ADMIN")).isNotIn(401, 403);
        assertThat(estado(rGet("/admin/usuarios-app"), "ADMIN")).isEqualTo(403);
        assertThat(estado(rGet("/admin/pagos"), "ADMIN")).isEqualTo(403);
    }

    @Test
    void unaRutaInventadaDaForbiddenAAdminYOficinaYElRolEntrenadorYaNoExiste() {
        assertThat(estado(rGet("/admin/lo-que-sea"), "ADMIN")).isEqualTo(403);
        assertThat(estado(rGet("/admin/lo-que-sea"), "OFICINA")).isEqualTo(403);
        assertThat(estado(rGet("/admin/pagos/lo-que-sea/mas"), "ADMIN")).isEqualTo(403);
        for (Ruta ruta : List.of(rGet("/admin/admin"), rGet("/admin/pagos"), rGet("/admin/noticias"), rGet("/admin"))) {
            assertThat(estado(ruta, "ENTRENADOR")).as(ruta.url()).isEqualTo(403);
        }
    }

    @Test
    void sinSesionLasRutasDelPanelVanAlLogin() throws Exception {
        var resultado = mockMvc.perform(get("/admin/pagos")).andReturn().getResponse();
        assertThat(resultado.getStatus()).isEqualTo(302);
        assertThat(resultado.getRedirectedUrl()).endsWith("/login");
    }

    @Test
    void laEntradaAdminRedirigeASuPantallaDeCadaRol() throws Exception {
        assertThat(mockMvc.perform(get("/admin").with(user("u").roles("OFICINA"))).andReturn().getResponse()
                .getRedirectedUrl()).isEqualTo("/admin/pagos");
        assertThat(mockMvc.perform(get("/admin").with(user("u").roles("ADMIN"))).andReturn().getResponse()
                .getRedirectedUrl()).isEqualTo("/admin/admin");
        assertThat(mockMvc.perform(get("/admin").with(user("u").roles("SUPER"))).andReturn().getResponse()
                .getRedirectedUrl()).isEqualTo("/admin/admin");
    }

    // ---- Login ----

    private void crearUsuario(String usuario, String rol, int activo) {
        jdbc.update("DELETE FROM usuarios WHERE usuario = ?", usuario);
        jdbc.update("INSERT INTO usuarios (usuario, password, rol, activo) VALUES (?, ?, ?, ?)", usuario,
                new BCryptPasswordEncoder().encode(usuario), rol, activo);
    }

    private String destinoTrasLogin(String usuario, String password) throws Exception {
        var respuesta = mockMvc.perform(post("/login").with(csrf()).param("username", usuario)
                .param("password", password)).andReturn().getResponse();
        assertThat(respuesta.getStatus()).isEqualTo(302);
        return respuesta.getRedirectedUrl();
    }

    @Test
    void elLoginDeCadaRolVaASuPantalla() throws Exception {
        crearUsuario("ptest_oficina", "OFICINA", 1);
        crearUsuario("ptest_admin", "ADMIN", 1);
        crearUsuario("ptest_super", "SUPER", 1);

        assertThat(destinoTrasLogin("ptest_oficina", "ptest_oficina")).endsWith("/admin/pagos");
        assertThat(destinoTrasLogin("ptest_admin", "ptest_admin")).endsWith("/admin/admin");
        assertThat(destinoTrasLogin("ptest_super", "ptest_super")).endsWith("/admin/admin");
    }

    @Test
    void unUsuarioDesactivadoNoPuedeEntrarYElErrorEsElMismoQueConCredencialesIncorrectas() throws Exception {
        crearUsuario("ptest_baja", "ADMIN", 0);
        crearUsuario("ptest_alta", "ADMIN", 1);

        String desactivado = destinoTrasLogin("ptest_baja", "ptest_baja");
        String incorrecta = destinoTrasLogin("ptest_alta", "otra_clave");

        assertThat(desactivado).endsWith("/login?error=true");
        assertThat(desactivado).isEqualTo(incorrecta);
    }

    @Test
    void trasElLoginVaALaUrlGuardadaSiElRolPuedeEntrarYSiNoASuPantalla() throws Exception {
        var oficina = List.of(new SimpleGrantedAuthority("ROLE_OFICINA"));
        var token = new UsernamePasswordAuthenticationToken("u", "n/a", oficina);

        assertThat(redireccion("/admin/noticias", token)).contains("/admin/noticias");
        assertThat(redireccion("/admin/pagos/morosidad", token)).contains("/admin/pagos/morosidad");
        assertThat(redireccion("/admin/jugadores", token)).isEqualTo("/admin/pagos");
        assertThat(redireccion(null, token)).isEqualTo("/admin/pagos");
        assertThat(redireccion("/admin/pagos/temporadas",
                new UsernamePasswordAuthenticationToken("u", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))))
                .isEqualTo("/admin/admin");
    }

    private String redireccion(String urlGuardada, UsernamePasswordAuthenticationToken token) throws IOException {
        MockHttpServletRequest peticion = new MockHttpServletRequest("GET", urlGuardada == null ? "/login" : urlGuardada);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        if (urlGuardada != null) {
            new HttpSessionRequestCache().saveRequest(peticion, respuesta);
        }
        MockHttpServletRequest login = new MockHttpServletRequest("POST", "/login");
        login.setSession(peticion.getSession());
        MockHttpServletResponse salida = new MockHttpServletResponse();
        new PanelAuthenticationSuccessHandler().onAuthenticationSuccess(login, salida, token);
        return salida.getRedirectedUrl();
    }

    // ---- Menú ----

    private String menu(String rol) throws Exception {
        String html = mockMvc.perform(get("/admin/noticias").with(user("panel").roles(rol))).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        int fin = html.indexOf("</nav>");
        assertThat(fin).as("la cabecera del panel se ha pintado para " + rol).isPositive();
        return html.substring(0, fin);
    }

    @Test
    void elMenuDeOficinaSoloTieneLoEconomicoYNoticias() throws Exception {
        String menu = menu("OFICINA");

        assertThat(menu).contains("Administración Económica").contains("/admin/pagos/morosidad")
                .contains("/admin/noticias").contains("Oficina");
        assertThat(menu).doesNotContain("Administración Deportiva").doesNotContain("Administración General")
                .doesNotContain("/admin/pagos/temporadas").doesNotContain("Calendario/Resultados");
    }

    @Test
    void elMenuDeAdminNoTieneEquiposFfcvNiNuevaTemporadaNiTemporadas() throws Exception {
        String menu = menu("ADMIN");

        assertThat(menu).contains("Administración Deportiva").contains("Calendario/Resultados")
                .contains("/admin/noticias").contains("Administración</span>");
        assertThat(menu).doesNotContain("/admin/equipos-ffcv").doesNotContain("/admin/nueva-temporada")
                .doesNotContain("/admin/pagos/temporadas").doesNotContain("Administración General")
                .doesNotContain("Administración Económica");
    }

    @Test
    void elMenuDeSuperTieneTodoYSeLlamaAdministracionGeneral() throws Exception {
        String menu = menu("SUPER");

        assertThat(menu).contains("Administración Deportiva").contains("Administración Económica")
                .contains("Administración General").contains("/admin/equipos-ffcv").contains("/admin/nueva-temporada")
                .contains("/admin/pagos/temporadas").contains("Calendario/Resultados").contains("/admin/noticias")
                .contains("Superadministrador");
        assertThat(menu).doesNotContain("Administración de la App");
        // Equipos FFCV ya no cuelga de Administración Deportiva
        int deportiva = menu.indexOf("navbarDropdownDeportivo");
        int economica = menu.indexOf("navbarDropdownPagos");
        assertThat(menu.substring(deportiva, economica)).doesNotContain("/admin/equipos-ffcv");
        assertThat(menu.indexOf("/admin/equipos-ffcv")).isGreaterThan(menu.indexOf("navbarDropdownApp"));
    }
}
