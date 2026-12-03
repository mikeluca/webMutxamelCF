package com.mikedev.mutxamelcf.mvc.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.ConceptoPagoDTO;
import com.mikedev.mutxamelcf.model.CuotaJugadorDTO;
import com.mikedev.mutxamelcf.model.EquipoDTO;
import com.mikedev.mutxamelcf.model.JugadorDTO;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.BecadoService;
import com.mikedev.mutxamelcf.service.ConceptoPagoService;
import com.mikedev.mutxamelcf.service.CuotaJugadorService;
import com.mikedev.mutxamelcf.service.EquipoService;
import com.mikedev.mutxamelcf.service.JugadorService;
import com.mikedev.mutxamelcf.service.PagoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/**
 * Los filtros de Buscar y Equipo del "Resumen por equipo" de Pagos, con la plantilla y la seguridad reales. El filtrado
 * en sí ocurre en el navegador (pagos.html y static/js/filtros-panel.js): aquí se comprueba lo que el servidor pone en la
 * página (opciones, data-*, valores que llegan de la URL, el script que conserva los filtros). No hay un test de
 * JavaScript en el proyecto, así que el comportamiento al escribir no está probado de forma automática.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PagosFiltrosPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;
    @MockBean
    private TemporadaService temporadaService;
    @MockBean
    private ConceptoPagoService conceptoPagoService;
    @MockBean
    private CuotaJugadorService cuotaJugadorService;
    @MockBean
    private PagoService pagoService;
    @MockBean
    private BecadoService becadoService;
    @MockBean
    private JugadorService jugadorService;
    @MockBean
    private EquipoService equipoService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void datos() {
        reset(temporadaService, conceptoPagoService, cuotaJugadorService, pagoService, becadoService, jugadorService,
                equipoService);
        TemporadaDTO t1 = temporada(1, "2025/2026");
        TemporadaDTO t2 = temporada(2, "2024/2025");
        when(temporadaService.obtenerTodos()).thenReturn(List.of(t1, t2));
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(t1);
        when(temporadaService.obtenerPorId(1L)).thenReturn(t1);
        when(temporadaService.obtenerPorId(2L)).thenReturn(t2);

        // El orden del club: Alevín A, Alevín B, Infantil A (y Benjamín, que no tiene cuotas)
        when(equipoService.obtenerTodos()).thenReturn(List.of(equipo(9, "Alevín A"), equipo(7, "Alevín B"),
                equipo(8, "Infantil A"), equipo(5, "Benjamín A")));

        ConceptoPagoDTO concepto = new ConceptoPagoDTO();
        concepto.setId(10L);
        concepto.setTemporadaId(1L);
        concepto.setNombre("Cuota");
        concepto.setImporte(new BigDecimal("30"));
        when(conceptoPagoService.obtenerPorTemporada(1L)).thenReturn(List.of(concepto));
        ConceptoPagoDTO concepto2 = new ConceptoPagoDTO();
        concepto2.setId(11L);
        concepto2.setTemporadaId(2L);
        concepto2.setNombre("Cuota");
        concepto2.setImporte(new BigDecimal("30"));
        when(conceptoPagoService.obtenerPorTemporada(2L)).thenReturn(List.of(concepto2));

        // Las cuotas llegan en un orden distinto al del club (Infantil A primero) y hay un jugador sin equipo y uno
        // eliminado (el 99, que ya no existe)
        when(jugadorService.obtenerTodos()).thenReturn(List.of(
                jugador(1, "Pepe", "García López", "Alevín B", 7L),
                jugador(2, "Ana", "Pérez", "Infantil A", 8L),
                jugador(3, "Luis", "Mora", "Alevín A", 9L),
                jugador(4, "Sara", "Ruiz", null, null)));
        when(cuotaJugadorService.obtenerPorTemporada(1L)).thenReturn(List.of(cuota(100, 2, 10), cuota(101, 1, 10),
                cuota(102, 3, 10), cuota(103, 4, 10), cuota(104, 99, 10)));
        // En la otra temporada solo tiene cuotas Alevín B
        when(cuotaJugadorService.obtenerPorTemporada(2L)).thenReturn(List.of(cuota(200, 1, 11)));
        when(pagoService.obtenerPorCuotas(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of());
    }

    private static TemporadaDTO temporada(long id, String nombre) {
        TemporadaDTO t = new TemporadaDTO();
        t.setId(id);
        t.setNombre(nombre);
        return t;
    }

    private static EquipoDTO equipo(long id, String nombre) {
        EquipoDTO e = new EquipoDTO();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }

    private static JugadorDTO jugador(long id, String nombre, String apellidos, String equipo, Long equipoId) {
        JugadorDTO j = new JugadorDTO();
        j.setId(id);
        j.setNombre(nombre);
        j.setApellidos(apellidos);
        j.setEquipo(equipo);
        j.setEquipoId(equipoId);
        return j;
    }

    private static CuotaJugadorDTO cuota(long id, long jugadorId, long conceptoId) {
        CuotaJugadorDTO c = new CuotaJugadorDTO();
        c.setId(id);
        c.setJugadorId(jugadorId);
        c.setConceptoPagoId(conceptoId);
        c.setImporte(new BigDecimal("30"));
        return c;
    }

    private String pagina(String url) throws Exception {
        return mockMvc.perform(get(url).with(user("u").roles("SUPER"))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
    }

    @Test
    void elDesplegableTraeLosEquiposConCuotasEnElOrdenDelClubYSinEquipoAlFinal() throws Exception {
        String html = pagina("/admin/pagos");

        assertTrue(html.contains("<label for=\"filtroTexto\""), "label de Buscar");
        assertTrue(html.contains("<label for=\"filtroEquipo\""), "label de Equipo");
        assertTrue(html.contains("placeholder=\"Nombre o apellidos\""));
        String select = html.substring(html.indexOf("id=\"filtroEquipo\""));
        select = select.substring(0, select.indexOf("</select>"));
        int todos = select.indexOf(">Todos<");
        int alevinA = select.indexOf(">Alevín A<");
        int alevinB = select.indexOf(">Alevín B<");
        int infantil = select.indexOf(">Infantil A<");
        int sinEquipo = select.indexOf(">Sin equipo<");
        assertTrue(todos >= 0 && todos < alevinA && alevinA < alevinB && alevinB < infantil && infantil < sinEquipo,
                "Todos, Alevín A, Alevín B, Infantil A y Sin equipo, en ese orden: " + select);
        // Benjamín A existe en el club pero no tiene cuotas en la temporada
        assertTrue(!select.contains("Benjamín"));
        assertTrue(select.contains("value=\"sin-equipo\""));
    }

    @Test
    void sinJugadoresSinEquipoNoSaleLaOpcion() throws Exception {
        when(jugadorService.obtenerTodos()).thenReturn(List.of(jugador(1, "Pepe", "García López", "Alevín B", 7L)));
        when(cuotaJugadorService.obtenerPorTemporada(1L)).thenReturn(List.of(cuota(101, 1, 10)));

        mockMvc.perform(get("/admin/pagos").with(user("u").roles("SUPER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(">Sin equipo<"))));
    }

    @Test
    void cadaEquipoYCadaJugadorLlevanSusDataParaFiltrar() throws Exception {
        String html = pagina("/admin/pagos");

        assertTrue(html.contains("data-equipo=\"7\""));
        assertTrue(html.contains("data-equipo=\"8\""));
        assertTrue(html.contains("data-equipo=\"9\""));
        assertTrue(html.contains("data-equipo=\"sin-equipo\""));
        // Cada equipo, con su total de jugadores para el "3 de 18 jugadores"
        assertTrue(Pattern.compile("data-equipo=\"7\"\\s+data-total=\"1\"").matcher(html).find());
        assertTrue(html.contains("payment-team-count"));
        // El nombre ya normalizado: minúsculas y sin tildes
        assertTrue(html.contains("data-nombre=\"pepe garcia lopez\""));
        assertTrue(html.contains("data-nombre=\"ana perez\""));
        // El jugador eliminado no tiene nombre y se marca
        assertTrue(html.contains("data-eliminado=\"true\""));
        assertTrue(html.contains("data-eliminado=\"false\""));
        assertTrue(html.contains("Jugador eliminado"));
        // Para el lector de pantalla y para cuando no coincide nadie
        assertTrue(html.contains("aria-live=\"polite\""));
        assertTrue(html.contains("Ningún jugador coincide con los filtros."));
    }

    @Test
    void laUrlConQYEquipoDejaLosFiltrosPuestosAlCargar() throws Exception {
        String html = pagina("/admin/pagos?q=garcia pepe&equipo=7");

        assertTrue(html.contains("value=\"garcia pepe\""), "el texto de la URL en el campo");
        assertTrue(Pattern.compile("<option[^>]*value=\"7\"[^>]*selected=\"selected\"").matcher(html).find()
                || Pattern.compile("<option[^>]*selected=\"selected\"[^>]*value=\"7\"").matcher(html).find(),
                "el equipo de la URL elegido");
        assertTrue(!Pattern.compile("<option[^>]*value=\"8\"[^>]*selected").matcher(html).find());
    }

    @Test
    void unEquipoSinCuotasEnLaTemporadaNoSeOfreceYElDesplegableQuedaEnTodos() throws Exception {
        // Infantil A (8) no tiene cuotas en la temporada 2: sin opción, el navegador deja "Todos"
        String html = pagina("/admin/pagos?temporadaId=2&q=pepe&equipo=8");

        assertTrue(!html.contains("value=\"8\""));
        assertTrue(html.contains("value=\"pepe\""));
        assertTrue(!Pattern.compile("<option[^>]*selected").matcher(html.substring(html.indexOf("id=\"filtroEquipo\"")))
                .find());
    }

    @Test
    void cambiarDeTemporadaConservaQYEquipoEnLaUrl() throws Exception {
        String html = pagina("/admin/pagos?q=pepe&equipo=7");

        // El desplegable de temporada ya no envía solo el formulario: recarga con los tres parámetros
        assertTrue(html.contains("onchange=\"cambiarTemporada()\""));
        assertTrue(html.contains("function cambiarTemporada()"));
        assertTrue(Pattern.compile("FiltrosPanel\\.url\\('/admin/pagos',\\s*\\{\\s*temporadaId:[^}]*q: filtros\\.q,\\s*equipo: filtros\\.equipo")
                .matcher(html).find());
        // Y los filtros se guardan en la URL sin recargar, sin localStorage
        assertTrue(html.contains("FiltrosPanel.guardarEnUrl(filtros)"));
        assertTrue(!html.contains("localStorage"));
        assertTrue(html.contains("/js/filtros-panel.js"));
    }

    @Test
    void lasAccionesQueRedirigenVuelvenALaMismaUrlConSusFiltros() throws Exception {
        when(pagoService.obtenerPorId(5L)).thenReturn(null);

        mockMvc.perform(post("/admin/pagos/borrar").with(user("u").roles("SUPER")).with(csrf()).param("id", "5")
                .param("temporadaId", "2").param("q", "garcía pepe").param("equipo", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/pagos?temporadaId=2&q=garc%C3%ADa%20pepe&equipo=7"));
        // Sin filtros, como antes
        mockMvc.perform(post("/admin/pagos/borrar").with(user("u").roles("SUPER")).with(csrf()).param("id", "5"))
                .andExpect(redirectedUrl("/admin/pagos"));
        assertEquals("redirect:/admin/pagos?temporadaId=3&q=a&equipo=sin-equipo",
                new PagosController(temporadaService, conceptoPagoService, cuotaJugadorService, pagoService,
                        becadoService, jugadorService, equipoService)
                        .borrarPago(5L, 3L, "a", "sin-equipo",
                                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap()));
    }
}
