package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.ResumenFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** La página de Festivos del panel con la plantilla y la seguridad reales. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FestivosAdminPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;
    @MockBean
    private PeriodoFestivoService periodoFestivoService;
    @MockBean
    private TemporadaService temporadaService;

    @Autowired
    private MockMvc mockMvc;

    private static PeriodoFestivoResponse navidad() {
        return new PeriodoFestivoResponse(7L, 5L, "Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), 16,
                true, List.of());
    }

    private static PeriodoFestivoResponse semanaSanta() {
        return new PeriodoFestivoResponse(8L, 5L, "Semana Santa", LocalDate.of(2027, 3, 25), LocalDate.of(2027, 4, 5), 12,
                false, List.of("Alevín", "Infantil"));
    }

    @BeforeEach
    void datos() {
        reset(periodoFestivoService, temporadaService);

        TemporadaDTO actual = new TemporadaDTO();
        actual.setId(5L);
        actual.setNombre("2026/2027");
        actual.setFechaInicio(Date.valueOf("2026-08-01"));
        actual.setFechaFin(Date.valueOf("2027-06-30"));
        TemporadaDTO anterior = new TemporadaDTO();
        anterior.setId(4L);
        anterior.setNombre("2025/2026");

        when(temporadaService.obtenerTodos()).thenReturn(List.of(actual, anterior));
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(actual);
        when(temporadaService.obtenerPorId(5L)).thenReturn(actual);
        when(periodoFestivoService.categorias()).thenReturn(List.of("Benjamín", "Alevín", "Infantil"));
        when(periodoFestivoService.listar(5L)).thenReturn(List.of(navidad(), semanaSanta()));
    }

    @Test
    void laListaEnseñaNombreFechasDiasYATodoElClubOLasCategorias() throws Exception {
        mockMvc.perform(get("/admin/festivos").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Navidad")))
                .andExpect(content().string(containsString("22/12/2026")))
                .andExpect(content().string(containsString("06/01/2027")))
                .andExpect(content().string(containsString(">16<")))
                .andExpect(content().string(containsString("Todo el club")))
                .andExpect(content().string(containsString("Alevín, Infantil")))
                // El selector de temporada, y editar y borrar con su confirmación
                .andExpect(content().string(containsString("2025/2026")))
                .andExpect(content().string(containsString("editar=7")))
                .andExpect(content().string(containsString("Se volverán a generar los entrenamientos de esas fechas.")))
                .andExpect(content().string(containsString("action=\"/admin/festivos/borrar\"")))
                // El menú de Administración Deportiva trae la entrada
                .andExpect(content().string(containsString("href=\"/admin/festivos\"")));
    }

    @Test
    void elFormularioTraeLasCategoriasEnElOrdenDelClubYLaCasillaDeTodoElClub() throws Exception {
        String html = mockMvc.perform(get("/admin/festivos").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"todoElClub\"");
        int formulario = html.indexOf("id=\"formFestivo\"");
        int benjamin = html.indexOf("value=\"Benjamín\"", formulario);
        int alevin = html.indexOf("value=\"Alevín\"", formulario);
        int infantil = html.indexOf("value=\"Infantil\"", formulario);

        assertThat(formulario).isPositive();
        assertThat(benjamin).isPositive().isLessThan(alevin);
        assertThat(alevin).isLessThan(infantil);
    }

    @Test
    void editarCargaElPeriodoEnElFormularioConSusCategoriasMarcadas() throws Exception {
        String html = mockMvc.perform(get("/admin/festivos?temporadaId=5&editar=8").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        String formulario = html.substring(html.indexOf("id=\"formFestivo\""));

        assertThat(formulario).contains("name=\"id\"").contains("value=\"Semana Santa\"").contains("value=\"2027-03-25\"");
        assertThat(formulario).containsPattern("value=\"Alevín\"[^>]*checked");
        assertThat(formulario).containsPattern("value=\"Infantil\"[^>]*checked");
        assertThat(formulario).doesNotContainPattern("value=\"Benjamín\"[^>]*checked");
    }

    @Test
    void crearConCategoriasLlamaAlServicioConElUsuarioDelPanelYMuestraElResumen() throws Exception {
        when(periodoFestivoService.crear(eq(null), eq("coordi"), any())).thenReturn(
                new PeriodoFestivoOperacionResponse(semanaSanta(), new ResumenFestivo(32, 2, 5, 0)));

        mockMvc.perform(post("/admin/festivos/guardar").with(user("coordi").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("nombre", "Semana Santa").param("fechaInicio", "2027-03-25")
                .param("fechaFin", "2027-04-05").param("categorias", "Alevín").param("categorias", "Infantil"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/festivos?temporadaId=5"))
                .andExpect(flash().attribute("mensaje", containsString(
                        "Se han quitado 34 entrenamientos (2 cancelados porque tenían actividad). Se ha avisado a 5 equipos.")));

        ArgumentCaptor<PeriodoFestivoRequest> captor = ArgumentCaptor.forClass(PeriodoFestivoRequest.class);
        verify(periodoFestivoService).crear(eq(null), eq("coordi"), captor.capture());

        PeriodoFestivoRequest request = captor.getValue();

        // Sin la casilla "Todo el club" marcada, solo esas categorías
        assertThat(request.getTodoElClub()).isFalse();
        assertThat(request.getCategorias()).containsExactly("Alevín", "Infantil");
        assertThat(request.getFechaInicio()).isEqualTo(LocalDate.of(2027, 3, 25));
        assertThat(request.getFechaFin()).isEqualTo(LocalDate.of(2027, 4, 5));
        assertThat(request.getTemporadaId()).isEqualTo(5L);
    }

    @Test
    void conTodoElClubMarcadoEditaYUnErrorDelServidorSeMuestra() throws Exception {
        when(periodoFestivoService.actualizar(eq(null), eq("admin"), eq(7L), any()))
                .thenThrow(new IllegalArgumentException("Un periodo festivo no puede durar más de 90 días"));

        mockMvc.perform(post("/admin/festivos/guardar").with(user("admin").roles("SUPER")).with(csrf())
                .param("id", "7").param("temporadaId", "5").param("nombre", "Navidad").param("fechaInicio", "2026-12-22")
                .param("fechaFin", "2027-01-06").param("todoElClub", "on"))
                .andExpect(redirectedUrl("/admin/festivos?temporadaId=5"))
                .andExpect(flash().attribute("error", "Un periodo festivo no puede durar más de 90 días"));

        ArgumentCaptor<PeriodoFestivoRequest> captor = ArgumentCaptor.forClass(PeriodoFestivoRequest.class);
        verify(periodoFestivoService).actualizar(eq(null), eq("admin"), eq(7L), captor.capture());
        assertThat(captor.getValue().getTodoElClub()).isTrue();
    }

    @Test
    void borrarMuestraElResumenDeLoRegenerado() throws Exception {
        when(periodoFestivoService.eliminar(null, "admin", 7L))
                .thenReturn(new PeriodoFestivoOperacionResponse(null, new ResumenFestivo(0, 0, 0, 18)));

        mockMvc.perform(post("/admin/festivos/borrar").with(user("admin").roles("ADMIN")).with(csrf()).param("id", "7")
                .param("temporadaId", "5"))
                .andExpect(redirectedUrl("/admin/festivos?temporadaId=5"))
                .andExpect(flash().attribute("mensaje", containsString("Se han vuelto a generar 18 entrenamientos.")));
    }

    @Test
    void copiarDeLaTemporadaAnteriorPropoleLasFechasSinGuardarNadaYAvisaDeLaSemanaSanta() throws Exception {
        when(periodoFestivoService.proponerDeTemporadaAnterior(5L)).thenReturn(List.of(
                new PeriodoFestivoResponse(null, 5L, "Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), 16,
                        true, List.of()),
                new PeriodoFestivoResponse(null, 5L, "Semana Santa", LocalDate.of(2027, 3, 30), LocalDate.of(2027, 4, 6), 8,
                        false, List.of("Alevín"))));

        mockMvc.perform(get("/admin/festivos?temporadaId=5&copiar=1").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Propuesta de la temporada anterior")))
                .andExpect(content().string(containsString("la Semana Santa cambia de fecha cada año")))
                .andExpect(content().string(containsString("value=\"2027-03-30\"")))
                .andExpect(content().string(containsString("Nada se guarda hasta que pulses")));

        verify(periodoFestivoService, never()).crear(any(), any(), any());
    }

    @Test
    void sinCopiarNoSaleLaPropuesta() throws Exception {
        mockMvc.perform(get("/admin/festivos").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(not(containsString("Propuesta de la temporada anterior"))));
    }

    @Test
    void unEntrenadorDelPanelNoEntra() throws Exception {
        mockMvc.perform(get("/admin/festivos").with(user("entrenador").roles("ENTRENADOR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/festivos/guardar").with(user("entrenador").roles("ENTRENADOR")).with(csrf())
                .param("temporadaId", "5").param("nombre", "x")).andExpect(status().isForbidden());
    }

    @Test
    void elFormularioTraeElDesplegableDeTemasLaCasillaSoloTemaYLaAyuda() throws Exception {
        mockMvc.perform(get("/admin/festivos").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"temaArranque\"")))
                .andExpect(content().string(containsString("<option value=\"\">Ninguno</option>")))
                .andExpect(content().string(containsString(">Navidad</option>")))
                .andExpect(content().string(containsString(">Día de Reyes</option>")))
                .andExpect(content().string(containsString(">Festes de Moros i Cristians</option>")))
                .andExpect(content().string(containsString(">Día del cáncer de mama</option>")))
                .andExpect(content().string(not(containsString(">Pascua</option>"))))
                .andExpect(content().string(not(containsString("Hogueras (Fogueres)</option>"))))
                .andExpect(content().string(containsString("name=\"soloTema\"")))
                .andExpect(content().string(containsString("Solo tema (no quita entrenamientos ni avisa)")))
                .andExpect(content().string(containsString("la pantalla de arranque de la app lleva adornos de esa")))
                .andExpect(content().string(containsString("Tema de la app hoy: ninguno")));
    }

    @Test
    void arribaDiceElTemaDeHoyYLaListaEtiquetaElTemaYSoloTema() throws Exception {
        when(periodoFestivoService.temaActivoHoy()).thenReturn(new com.mikedev.mutxamelcf.model.TemaArranqueActivo(
                com.mikedev.mutxamelcf.model.TemaArranque.NAVIDAD, "Navidad", LocalDate.of(2026, 12, 22),
                LocalDate.of(2027, 1, 6)));
        when(periodoFestivoService.listar(5L)).thenReturn(List.of(
                new PeriodoFestivoResponse(7L, 5L, "Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), 16,
                        true, List.of(), "NAVIDAD", false),
                new PeriodoFestivoResponse(9L, 5L, "Cáncer de mama", LocalDate.of(2026, 10, 19),
                        LocalDate.of(2026, 10, 19), 1, true, List.of(), "CANCER_MAMA", true)));

        mockMvc.perform(get("/admin/festivos").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tema de la app hoy: Navidad (festivo &quot;Navidad&quot;, 22/12")))
                .andExpect(content().string(containsString("etiqueta-tema")))
                .andExpect(content().string(containsString("Día del cáncer de mama</span>")))
                .andExpect(content().string(containsString("etiqueta-solo-tema")));
    }

    @Test
    void guardarMandaElTemaYSoloTemaEnLaPeticion() throws Exception {
        when(periodoFestivoService.crear(any(), any(), any()))
                .thenReturn(new PeriodoFestivoOperacionResponse(navidad(), new ResumenFestivo(0, 0, 0, 0)));

        mockMvc.perform(post("/admin/festivos/guardar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("nombre", "Cáncer de mama").param("fechaInicio", "2026-10-19")
                .param("fechaFin", "2026-10-19").param("todoElClub", "on").param("temaArranque", "CANCER_MAMA")
                .param("soloTema", "on")).andExpect(status().is3xxRedirection());

        ArgumentCaptor<PeriodoFestivoRequest> captor = ArgumentCaptor.forClass(PeriodoFestivoRequest.class);
        verify(periodoFestivoService).crear(any(), any(), captor.capture());

        assertThat(captor.getValue().getTemaArranque()).isEqualTo("CANCER_MAMA");
        assertThat(captor.getValue().isTemaArranqueIndicado()).isTrue();
        assertThat(captor.getValue().getSoloTema()).isTrue();
    }

    @Test
    void guardarSinTemaMandaLosCamposVaciosParaQueSeQuiteElTema() throws Exception {
        when(periodoFestivoService.crear(any(), any(), any()))
                .thenReturn(new PeriodoFestivoOperacionResponse(navidad(), new ResumenFestivo(0, 0, 0, 0)));

        mockMvc.perform(post("/admin/festivos/guardar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("nombre", "Navidad").param("fechaInicio", "2026-12-22")
                .param("fechaFin", "2027-01-06").param("todoElClub", "on").param("temaArranque", ""))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<PeriodoFestivoRequest> captor = ArgumentCaptor.forClass(PeriodoFestivoRequest.class);
        verify(periodoFestivoService).crear(any(), any(), captor.capture());

        assertThat(captor.getValue().isTemaArranqueIndicado()).isTrue();
        assertThat(captor.getValue().isSoloTemaIndicado()).isTrue();
        assertThat(captor.getValue().getSoloTema()).isFalse();
    }
}
