package com.mikedev.mutxamelcf.mvc.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.CambioHorario;
import com.mikedev.mutxamelcf.model.CambiosDeEquipo;
import com.mikedev.mutxamelcf.model.ComparacionBorrador;
import com.mikedev.mutxamelcf.model.CuadranteBorradorResponse;
import com.mikedev.mutxamelcf.model.DatosHorario;
import com.mikedev.mutxamelcf.model.EquipoSinHorarioResponse;
import com.mikedev.mutxamelcf.model.HorarioBorradorFila;
import com.mikedev.mutxamelcf.model.PartidoCasaFila;
import com.mikedev.mutxamelcf.model.PartidosCasaResponse;
import com.mikedev.mutxamelcf.model.ResultadoCarga;
import com.mikedev.mutxamelcf.model.ResumenHorario;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioBorradorService;
import com.mikedev.mutxamelcf.service.PartidosCasaService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** La pantalla /admin/horarios del panel con la plantilla y la seguridad reales. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HorariosAdminPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;
    @MockBean
    private HorarioBorradorService borradorService;
    @MockBean
    private TemporadaService temporadaService;
    @MockBean
    private PartidosCasaService partidosCasaService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void datos() {
        reset(borradorService, temporadaService, partidosCasaService);

        TemporadaDTO actual = new TemporadaDTO();
        actual.setId(5L);
        actual.setNombre("2026/2027");
        actual.setFechaInicio(Date.valueOf("2026-08-01"));
        actual.setFechaFin(Date.valueOf("2027-06-30"));

        when(temporadaService.obtenerTodos()).thenReturn(List.of(actual));
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(actual);
        when(temporadaService.obtenerPorId(5L)).thenReturn(actual);
        when(borradorService.cuadrante(5L)).thenReturn(sinBorrador());
        when(partidosCasaService.partidosEnCasa(any())).thenReturn(finDeSemana(List.of()));
    }

    private static HorarioBorradorFila fila(Long borradorId, Long horarioId, int dia, String hora, String estado,
            boolean cambiadoEnApp, DatosHorario antes) {
        return new HorarioBorradorFila(borradorId, horarioId, 10L, "Alevín A", "Alevín", 1, dia, hora, "19:30", "Els Oms",
                true, estado, cambiadoEnApp, antes);
    }

    private static CuadranteBorradorResponse sinBorrador() {
        List<HorarioBorradorFila> filas = List.of(fila(null, 20L, 2, "18:00", "SIN_CAMBIOS", false, null));
        return new CuadranteBorradorResponse(5L, false, false, 0, null, null, filas, filas,
                List.of(new EquipoSinHorarioResponse(11L, "Alevín B", "Alevín")), List.of("Els Oms"));
    }

    private static CuadranteBorradorResponse conBorrador(int cambios) {
        List<HorarioBorradorFila> borrador = List.of(
                fila(1L, 20L, 3, "18:00", "MODIFICADO", false, new DatosHorario(2, "18:00", "19:30", "Els Oms", true)),
                fila(2L, null, 5, "17:00", "NUEVO", false, null),
                fila(3L, 21L, 4, "18:00", "BORRADO", true, new DatosHorario(4, "18:00", "19:30", "Els Oms", true)));
        return new CuadranteBorradorResponse(5L, true, false, cambios, "ana", "21/12/2026 10:15", borrador,
                sinBorrador().publicados(), List.of(), List.of("Els Oms"));
    }

    private static ComparacionBorrador comparacion(boolean conConflicto) {
        DatosHorario antes = new DatosHorario(2, "18:00", "19:30", "Els Oms", true);
        DatosHorario despues = new DatosHorario(3, "18:30", "20:00", "Campo 2", true);
        CambiosDeEquipo equipo = new CambiosDeEquipo(10L, "Alevín A", "Alevín", List.of(
                new CambioHorario(CambioHorario.MODIFICADO, 1L, 20L, 10L, "Alevín A", antes, despues, conConflicto),
                new CambioHorario(CambioHorario.NUEVO, 2L, null, 10L, "Alevín A", null,
                        new DatosHorario(5, "17:00", null, null, true), false)));
        return new ComparacionBorrador(5L, true, false, 1, 1, 0, conConflicto ? 1 : 0, List.of(equipo),
                List.of(new CambioHorario(CambioHorario.CREADO_EN_APP, null, 30L, 11L, "Alevín B",
                        new DatosHorario(1, "16:00", null, null, true), null, false)));
    }

    // ---- la pantalla ------------------------------------------------------------------------------------------------

    @Test
    void superYAdminVenElCuadranteConSusDatosYElMenuTraeLaEntrada() throws Exception {
        for (String rol : List.of("SUPER", "ADMIN")) {
            mockMvc.perform(get("/admin/horarios").with(user("u").roles(rol)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Entrenamientos (lunes a viernes)")))
                    .andExpect(content().string(containsString("Alev\\u00EDn A")))
                    .andExpect(content().string(containsString("Alev\\u00EDn B")))
                    .andExpect(content().string(containsString("Nuevo horario")))
                    .andExpect(content().string(containsString("href=\"/admin/horarios\"")));
        }
    }

    @Test
    void laOficinaYElResto_NoEntran() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("o").roles("OFICINA"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/horarios").with(user("e").roles("ENTRENADOR"))).andExpect(status().isForbidden());
    }

    @Test
    void sinBorradorSaleLaNotaYNoLaBandaNiCargar() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Los cambios que hagas aquí se guardan en un borrador y no "
                        + "llegan a la app hasta que pulses Cargar en la app.")))
                .andExpect(content().string(not(containsString("id=\"bandaBorrador\""))))
                .andExpect(content().string(not(containsString("id=\"btnCargar\""))));
    }

    @Test
    void conBorradorSaleLaBandaConLosBotonesYLasMarcas() throws Exception {
        when(borradorService.cuadrante(5L)).thenReturn(conBorrador(3));

        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"bandaBorrador\"")))
                .andExpect(content().string(containsString("3 cambios")))
                .andExpect(content().string(containsString("sin cargar en la app")))
                .andExpect(content().string(containsString("último cambio: ana, 21/12/2026 10:15")))
                .andExpect(content().string(containsString("Cargar en la app")))
                .andExpect(content().string(containsString("href=\"/admin/horarios/cargar\"")))
                .andExpect(content().string(containsString("Descartar borrador")))
                .andExpect(content().string(containsString("Ver lo que hay en la app")))
                // Las marcas del cuadrante y de la tabla
                .andExpect(content().string(containsString("estado\\\":\\\"NUEVO\\\"")))
                .andExpect(content().string(containsString("estado\\\":\\\"MODIFICADO\\\"")))
                .andExpect(content().string(containsString("estado\\\":\\\"BORRADO\\\"")))
                .andExpect(content().string(containsString("cambiadoEnApp\\\":true")))
                .andExpect(content().string(containsString("Se quitará")))
                .andExpect(content().string(containsString("<th>Estado</th>")))
                // Ya no sale la nota del primer cambio
                .andExpect(content().string(not(containsString("id=\"notaBorrador\""))));
    }

    @Test
    void sinCambiosEnElBorradorCargarSaleDeshabilitado() throws Exception {
        when(borradorService.cuadrante(5L)).thenReturn(conBorrador(0));

        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btnCargar\" disabled")))
                .andExpect(content().string(not(containsString("href=\"/admin/horarios/cargar\""))));
    }

    @Test
    void unaTemporadaQueNoEsLaActivaEsDeSoloLecturaYSiempreMuestraLoPublicado() throws Exception {
        TemporadaDTO pasada = new TemporadaDTO();
        pasada.setId(4L);
        pasada.setNombre("2025/2026");
        when(temporadaService.obtenerPorId(4L)).thenReturn(pasada);
        when(borradorService.cuadrante(4L))
                .thenReturn(new CuadranteBorradorResponse(4L, false, false, 0, null, null, List.of(), List.of(), List.of(),
                        List.of()));

        mockMvc.perform(get("/admin/horarios?temporadaId=4").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"btnNuevo\""))))
                .andExpect(content().string(not(containsString("id=\"bandaBorrador\""))))
                .andExpect(content().string(not(containsString("id=\"notaBorrador\""))))
                .andExpect(content().string(containsString("Estás viendo la temporada 2025/2026: solo lectura. "
                        + "Los horarios se cambian en la temporada activa.")));
    }

    @Test
    void laTemporadaActivaSiTieneElBotonNuevoYNoElAvisoDeSoloLectura() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(content().string(containsString("id=\"btnNuevo\"")))
                .andExpect(content().string(not(containsString("solo lectura. Los horarios"))));
    }

    @Test
    void unHorarioAntiguoFueraDeLaFranjaSeSigueListandoConSuAviso() throws Exception {
        List<HorarioBorradorFila> filas = List.of(
                fila(null, 20L, 2, "18:00", "SIN_CAMBIOS", false, null),
                fila(null, 21L, 3, "14:00", "SIN_CAMBIOS", false, null));
        when(borradorService.cuadrante(5L)).thenReturn(new CuadranteBorradorResponse(5L, false, false, 0, null, null,
                filas, filas, List.of(), List.of()));

        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"avisoFueraDeFranja\"")))
                .andExpect(content().string(containsString("Hay horarios fuera de la franja de 15:00 a 23:00")))
                // El horario de las 14:00 sigue en los datos del cuadrante
                .andExpect(content().string(containsString("hora\\\":\\\"14:00")));
    }

    @Test
    void sinHorariosFueraDeLaFranjaNoSaleElAvisoYElModalLlevaMinYMax() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(content().string(not(containsString("Hay horarios fuera de la franja"))))
                .andExpect(content().string(not(containsString("type=\"time\""))))
                .andExpect(content().string(containsString("id=\"campoHoraH\"")))
                .andExpect(content().string(containsString("id=\"campoFinM\"")))
                .andExpect(content().string(containsString("id=\"campoLugarSel\"")))
                .andExpect(content().string(containsString("Otro…")))
                .andExpect(content().string(containsString("<textarea class=\"form-control\" id=\"campoObservaciones\" name=\"observaciones\"")))
                .andExpect(content().string(containsString("Solo lo ve el cuerpo técnico")))
                .andExpect(content().string(containsString("Los entrenamientos del horario semanal son entre las 15:00 y las 23:00.")));
    }

    @Test
    void elModalLlevaElSelectDeZonaOcultoYLaPaginaTraeLaVistaPorDia() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"grupoZona\" hidden")))
                .andExpect(content().string(containsString("<select class=\"form-select\" id=\"campoZona\" name=\"zona\">")))
                .andExpect(content().string(containsString("<option value=\"\">Sin zona</option>")))
                .andExpect(content().string(containsString("<option value=\"MITAD_1\">Mitad 1</option>")))
                // La zona solo sale con el lugar Els Oms Fútbol
                .andExpect(content().string(containsString("lugarElegido() === LUGARES[0]")))
                // Vista Semana | Día y selector de día; la vista y el día salen de la URL
                .andExpect(content().string(containsString("id=\"btnVistaSemana\"")))
                .andExpect(content().string(containsString("id=\"btnVistaDia\"")))
                .andExpect(content().string(containsString("id=\"selectorDia\"")))
                .andExpect(content().string(containsString("params.get('vista') === 'dia'")))
                .andExpect(content().string(containsString("params.get('dia')")))
                // Sub-columnas del día y columna Zona de la tabla para imprimir
                .andExpect(content().string(containsString("Els Oms · sin zona")))
                .andExpect(content().string(containsString("<th>Zona</th>")));
    }

    @Test
    void elCuadranteUsaBloquesPorTramosQueSeVenComoUnaSolaPieza() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/js/horarios-cuadrante.js")))
                // Un div por rectángulo, todos los de un horario con el mismo data-horario-id, resaltados a la vez
                .andExpect(content().string(containsString("btn.dataset.horarioId = id")))
                .andExpect(content().string(containsString("HorariosCuadrante.tramosDeBloques(")))
                .andExpect(content().string(containsString("[data-horario-id=")))
                // Ya no hay carriles fijos por equipo
                .andExpect(content().string(not(containsString("carriles"))));

        String js = new String(new org.springframework.core.io.ClassPathResource("static/js/horarios-cuadrante.js")
                .getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

        org.assertj.core.api.Assertions.assertThat(js).contains("function tramosDeBloques(bloques)")
                .contains("b.inicio < z && b.fin > a").contains("todoAncho")
                .contains("DURACION_NORMAL = 90").contains("function textoQueCabe(nombre, codigo, cabeNombre)").doesNotContain("ANCHO_COMPLETO").contains("function codigoEquipo(").contains("function recorteDia(")
                .contains("['Primer Equipo', '1er Equipo']").contains("['Prebenjamín', 'PreB']").contains("['Veteranos', 'Vet']")
                .doesNotContain("abreviarEquipo").doesNotContain("ABREVIATURAS").doesNotContain("'letra'");
    }

    @Test
    void elCuadranteSeLeeMejorBloquesLimpiosFichaLeyendaConFiltroYScrollConColumnasFijas() throws Exception {
        String html = mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                // La leyenda son botones con aria-pressed y el contador de horarios a la vista
                .contains("aria-pressed=\"'").contains("data-cat=\"").contains("' (' + cuenta(c) + ')")
                .contains("Ver todas").contains("params.get('resaltar')").contains("resaltar: Array.from(categoriasResaltadas)")
                .contains(".bloque.atenuado { opacity: .25")
                // Con un borrador solo de horarios nuevos no salen los puntos de estado
                .contains("(h.estado || 'SIN_CAMBIOS') !== 'NUEVO'").contains("conPuntos && estado !== 'SIN_CAMBIOS'")
                // La duración normal ya no se repite en cada bloque: solo la etiqueta cuando no es la normal
                .doesNotContain("· 1 h 30").doesNotContain("class=\"etq\"").doesNotContain("btn.title")
                .contains("etiquetaDuracion(").contains("className = 'dur'")
                // Texto según el tamaño real, medido después de pintar y al cambiar el tamaño
                .contains("getBoundingClientRect()").contains("new ResizeObserver(")
                // Ficha flotante en vez del title del navegador (también con el teclado)
                .contains("id=\"ficha\"").contains("addEventListener('focus'").contains("pointer-events: none")
                // Cuadrante con scroll propio, columna de horas y cabeceras fijas, y mínimo por sub-columna
                .contains(".cuadrante-scroll { overflow: auto").contains(".etiqueta-hora { position: sticky; left: 0")
                .contains(".cabecera-dia { position: sticky; top: 0").contains("minCol: esDia ? 150 : 90")
                .contains("recorteDia(")
                // El nombre completo sale siempre que quepa de verdad (medido), sin umbral fijo de ancho
                .contains("HorariosCuadrante.textoQueCabe(").contains("HorariosCuadrante.franjaQueCabe(").contains("class=\"medida\"")
                .contains("getBoundingClientRect().width <= disponible")
                // Sin el modo «solo la letra»: nombre completo o código corto, y separación entre horarios distintos
                .doesNotContain("bloque.letra").doesNotContain("classList.toggle('letra'").contains("es-codigo").contains("l codigo")
                .contains("'calc(' + (r.ancho * 100) + '% - 2px)'").contains("btn.style.marginLeft = 'calc(").contains("function separadores(")
                .contains("class=\"sep ");
    }

    @Test
    void laPaginaUsaTodoElAnchoEImprimeSoloElCuadranteEnA4Horizontal() throws Exception {
        String html = mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                // La página va centrada como las demás; solo el cuadrante ocupa el ancho de la ventana
                .containsPattern("<main class=\"admin-screen-shell lead\"")
                .doesNotContain("admin-screen-shell--ancho")
                .contains("width: max(100%, calc(var(--ancho-util) - 32px))").contains("document.documentElement.clientWidth")
                .contains("setProperty('--ancho-util'")
                // Impresión: A4 apaisado, solo el título y el cuadrante, con los colores
                .contains("@page { size: A4 landscape; margin: 8mm; }")
                .contains("print-color-adjust: exact").contains("id=\"tituloImpresion\"")
                .contains("window.addEventListener('beforeprint'").contains("window.addEventListener('afterprint'")
                .contains("alturaFila(").contains("(borrador sin cargar)")
                // El botón está junto a Semana / Día y la tabla ya no se imprime
                .containsPattern("(?s)id=\"barraVista\".*id=\"btnVistaDia\".*id=\"btnImprimir\"[^>]*>.*Imprimir cuadrante")
                .doesNotContain("para imprimir")
                .containsPattern("(?s)<section class=\"mt-4 no-print\">\\s*<h2 class=\"h5\">Equipos sin horario</h2>")
                .containsPattern("(?s)<section class=\"mt-4 no-print\">\\s*<h2 class=\"h5\">Vista en tabla</h2>");

        String js = new String(new org.springframework.core.io.ClassPathResource("static/js/horarios-cuadrante.js")
                .getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

        org.assertj.core.api.Assertions.assertThat(js).contains("function alturaFila(filas, medidas)").contains("IMPRESION");
    }

    // ---- los dos bloques: entrenamientos (L-V) y partidos en casa -----------------------------------------------------------

    private static PartidosCasaResponse finDeSemana(List<PartidoCasaFila> partidos) {
        return new PartidosCasaResponse("2026-12-18", "2026-12-19", "2026-12-20", "2026-12-21", partidos);
    }

    private static PartidoCasaFila partido(long id, String dia, int diaSemana, String hora) {
        return new PartidoCasaFila(id, 10L, "Alevín A", "Alevín", 1, dia, diaSemana, hora, "Hércules", "Els Oms", "F8", "F8",
                true, "Alevín Primera", 12, "/api/public/escudos-rivales/7?v=2", false);
    }

    @Test
    void laPaginaTieneLosDosBloquesYElDeEntrenamientosEsDeLunesAViernes() throws Exception {
        String html = mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("id=\"bloqueEntrenos\"").contains("Entrenamientos (lunes a viernes)")
                .contains("id=\"bloquePartidos\"").contains("id=\"cabeceraPartidos\"").contains("id=\"cuadrantePartidos\"")
                // Primero Entrenamientos y después Partidos en casa
                .containsPattern("(?s)id=\"bloqueEntrenos\".*id=\"bloquePartidos\"")
                // Entrenamientos solo pinta de lunes a viernes: ni sábado ni domingo
                .contains("const DIAS_ENTRENAMIENTO = [1, 2, 3, 4, 5];").contains("function pintarEntrenamientos(")
                .contains("const dias = esDia ? [diaVista] : DIAS_ENTRENAMIENTO;")
                .doesNotContain("conFinde")
                // Partidos: sábado y domingo siempre y viernes o lunes solo si ese día hay partido en casa (diasPartidos)
                .contains("HorariosCuadrante.diasPartidos(PARTIDOS.partidos)").contains("HorariosCuadrante.finPartidos(")
                .contains("Sin partidos en casa").contains("Partidos en casa sin hora").contains("id=\"partidosSinHora\"")
                // Cuadrante de solo lectura: al pulsar se abre el partido en Calendario/Resultados
                .contains("enlacePartido(").contains("?partido=")
                // Los dos bloques con su propio recorte de horas
                .contains("MIN_PARTIDOS_DEFECTO").contains("function pintarPartidos(");

        String js = new String(new org.springframework.core.io.ClassPathResource("static/js/horarios-cuadrante.js")
                .getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

        org.assertj.core.api.Assertions.assertThat(js).contains("function finPartidos(").contains("function diasPartidos(")
                .contains("DURACION_F11 = 120").contains("DURACION_F8 = 60");
    }

    @Test
    void loshorariosActivosDeSabadoODomingoSeAvisanEnElBloqueDeEntrenamientosConLosEquiposEnElTitle() throws Exception {
        List<HorarioBorradorFila> filas = List.of(
                fila(null, 20L, 2, "18:00", "SIN_CAMBIOS", false, null),
                fila(null, 21L, 6, "10:00", "SIN_CAMBIOS", false, null),
                new HorarioBorradorFila(null, 22L, 11L, "Alevín B", "Alevín", 2, 7, "11:00", "12:30", "Els Oms", true,
                        "SIN_CAMBIOS", false, null),
                new HorarioBorradorFila(null, 23L, 12L, "Infantil A", "Infantil", 3, 6, "11:00", "12:30", "Els Oms", false,
                        "SIN_CAMBIOS", false, null));
        when(borradorService.cuadrante(5L)).thenReturn(new CuadranteBorradorResponse(5L, false, false, 0, null, null, filas,
                filas, List.of(), List.of("Els Oms")));

        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"avisoFinDeSemana\"")))
                .andExpect(content().string(containsString("title=\"Alevín A, Alevín B\"")))
                .andExpect(content().string(containsString("Hay 2 horarios de entrenamiento en sábado o domingo que no se muestran aquí")));
    }

    @Test
    void sinHorariosDeFinDeSemanaNoSaleElAviso() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"avisoFinDeSemana\""))));
    }

    @Test
    void elFormularioDelHorarioSigueDejandoElegirCualquierDia() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(content().string(containsString("<option value=\"6\">Sábado</option>")))
                .andExpect(content().string(containsString("<option value=\"7\">Domingo</option>")));
    }

    @Test
    void sinFsSePideElFinDeSemanaDeHoyYConFsElElegido() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN"))).andExpect(status().isOk());
        verify(partidosCasaService).partidosEnCasa(null);

        mockMvc.perform(get("/admin/horarios?fs=2026-12-25").with(user("u").roles("ADMIN"))).andExpect(status().isOk());
        verify(partidosCasaService).partidosEnCasa(java.time.LocalDate.of(2026, 12, 25));

        // Una fecha que no es fecha vale como si no viniera
        mockMvc.perform(get("/admin/horarios?fs=pepe").with(user("u").roles("ADMIN"))).andExpect(status().isOk());
        verify(partidosCasaService, org.mockito.Mockito.times(2)).partidosEnCasa(null);
    }

    @Test
    void lasFlechasCambianFsDeSemanaEnSemana() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"fsAnterior\"")))
                .andExpect(content().string(containsString("id=\"fsSiguiente\"")))
                .andExpect(content().string(containsString("href=\"/admin/horarios?temporadaId=5&amp;fs=2026-12-11\"")))
                .andExpect(content().string(containsString("href=\"/admin/horarios?temporadaId=5&amp;fs=2026-12-25\"")))
                .andExpect(content().string(containsString("data-viernes=\"2026-12-18\"")));
    }

    @Test
    void losPartidosSalenEnElJsonDeLaPaginaYLaTemporadaNoLosCambia() throws Exception {
        when(partidosCasaService.partidosEnCasa(any())).thenReturn(finDeSemana(List.of(
                partido(1L, "2026-12-18", 5, "18:00"), partido(2L, "2026-12-19", 6, null))));

        mockMvc.perform(get("/admin/horarios?temporadaId=5&fs=2026-12-18").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("diaSemana\\\":5")))
                .andExpect(content().string(containsString("columna\\\":\\\"F8\\\"")))
                .andExpect(content().string(containsString("escudoUrl\\\":\\\"\\/api\\/public\\/escudos-rivales\\/7?v=2")));
    }

    @Test
    void siFallaLaBaseDeDatosDeLosPartidosLaPaginaSigueYAvisa() throws Exception {
        when(partidosCasaService.partidosEnCasa(any())).thenThrow(new org.springframework.dao.DataRetrievalFailureException("x"));

        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No se han podido cargar los partidos en casa")))
                .andExpect(content().string(containsString("Entrenamientos (lunes a viernes)")));
    }

    @Test
    void elDesplegableDeImprimirTieneLasDosOpcionesYElBotonDeDiaImprimeLoQueSeVe() throws Exception {
        String html = mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("id=\"menuImprimir\"").contains("data-bs-toggle=\"dropdown\"")
                .contains("id=\"btnImprimirEntrenos\"").contains("Imprimir entrenamientos")
                .contains("id=\"btnImprimirPartidos\"").contains("Imprimir partidos del fin de semana")
                .containsPattern("id=\"btnImprimir\"[^>]*hidden")
                // Cada opción imprime solo su bloque, en la misma hoja A4 apaisada
                .contains("prepararImpresion(['ent'])").contains("prepararImpresion(['par'])")
                .contains("main:not(.imprime-ent) > #bloqueEntrenos").contains("main:not(.imprime-par) > #bloquePartidos")
                .contains("id=\"tituloImpresionPartidos\"").contains("'Partidos en casa · ' + et.cabecera");
    }

    @Test
    void soloElCuadranteDeEntrenamientosVaATodoElAnchoYElDePartidosConElAnchoNormalDeLaPagina() throws Exception {
        String html = mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("<div class=\"cuadrante-scroll cuadrante-scroll--ancho\"><div id=\"cuadrante\"")
                .contains("<div class=\"cuadrante-scroll\"><div id=\"cuadrantePartidos\"")
                // El ancho completo está solo en la clase del de entrenamientos, no en .cuadrante-scroll
                .containsPattern("\\.cuadrante-scroll \\{ overflow: auto; max-height: 78vh; border: 1px solid #dee2e6; \\}")
                .containsPattern("\\.cuadrante-scroll--ancho \\{ width: max\\(100%, calc\\(var\\(--ancho-util\\) - 32px\\)\\)")
                // Els Oms es un solo campo: finPartidos y avisos con F-11 y F-8 juntos, y contador en la cabecera
                .contains("PLAN_PARTIDOS").contains("HorariosCuadrante.avisosCampo(elsOms)").contains("en Els Oms");
    }

    // ---- guardar en el borrador -----------------------------------------------------------------------------------------

    @Test
    void guardarVaAlBorradorConElUsuarioDelPanelYNoMuestraResumenDeEntrenamientos() throws Exception {
        mockMvc.perform(post("/admin/horarios/guardar").with(user("coordi").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("equipoId", "10").param("diaSemana", "2").param("hora", "18:00")
                .param("horaFin", "19:30").param("lugar", "Els Oms").param("activo", "on"))
                .andExpect(redirectedUrl("/admin/horarios?temporadaId=5"))
                .andExpect(flash().attribute("mensaje", "Guardado en el borrador. No llega a la app hasta que pulses "
                        + "Cargar en la app."));

        verify(borradorService).guardar("coordi", 5L, null, null, 10L, 2, "18:00", "19:30", "Els Oms", null, null, true);
    }

    @Test
    void editarEnviaLaFilaDelBorradorYLaCasillaActivo() throws Exception {
        mockMvc.perform(post("/admin/horarios/guardar").with(user("admin").roles("SUPER")).with(csrf())
                .param("borradorId", "7").param("horarioId", "20").param("temporadaId", "5").param("diaSemana", "2")
                .param("hora", "19:00").param("horaFin", "").param("lugar", ""))
                .andExpect(flash().attribute("mensaje", containsString("Guardado en el borrador")));

        verify(borradorService).guardar("admin", 5L, 7L, 20L, null, 2, "19:00", "", "", null, null, false);
    }

    @Test
    void unErrorDeValidacionSeMuestra() throws Exception {
        org.mockito.Mockito.doThrow(new IllegalArgumentException("El entrenamiento no puede durar más de 3 horas"))
                .when(borradorService).guardar(eq("admin"), eq(5L), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                        org.mockito.ArgumentMatchers.anyBoolean());

        mockMvc.perform(post("/admin/horarios/guardar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("equipoId", "10").param("diaSemana", "2").param("hora", "18:00")
                .param("horaFin", "22:00"))
                .andExpect(flash().attribute("error", "El entrenamiento no puede durar más de 3 horas"));
    }

    @Test
    void borrarYRecuperarVanAlBorrador() throws Exception {
        mockMvc.perform(post("/admin/horarios/borrar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("borradorId", "7"))
                .andExpect(redirectedUrl("/admin/horarios?temporadaId=5"))
                .andExpect(flash().attribute("mensaje", containsString("Borrado en el borrador")));
        verify(borradorService).borrar("admin", 5L, 7L, null);

        mockMvc.perform(post("/admin/horarios/recuperar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("borradorId", "7"))
                .andExpect(redirectedUrl("/admin/horarios?temporadaId=5"));
        verify(borradorService).recuperar("admin", 5L, 7L);
    }

    // ---- cargar y descartar ---------------------------------------------------------------------------------------------

    @Test
    void laVistaPreviaEnseñaLosTotalesLosCambiosPorEquipoYLosCreadosEnLaApp() throws Exception {
        when(borradorService.comparar()).thenReturn(comparacion(false));

        mockMvc.perform(get("/admin/horarios/cargar").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Se crearán 1 horarios, se cambiarán 1 y se quitarán 0, en 1 "
                        + "equipos. Cada equipo afectado recibirá un aviso con su horario nuevo unos 10 minutos después.")))
                .andExpect(content().string(containsString("Martes 18:00–19:30 · Els Oms")))
                .andExpect(content().string(containsString("Miércoles 18:30–20:00 · Campo 2")))
                .andExpect(content().string(containsString("Se mantienen")))
                .andExpect(content().string(not(containsString("Sustituir también los cambiados en la app"))));
    }

    @Test
    void conCambiadosEnLaAppSaleLaCasillaObligatoriaYElAviso() throws Exception {
        when(borradorService.comparar()).thenReturn(comparacion(true));

        mockMvc.perform(get("/admin/horarios/cargar").with(user("u").roles("SUPER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cambiado en la app mientras tanto")))
                .andExpect(content().string(containsString("Sustituir también los cambiados en la app")))
                .andExpect(content().string(containsString("name=\"sustituir\"")))
                .andExpect(content().string(containsString("required")));
    }

    @Test
    void cargarAplicaElBorradorYMuestraElResumen() throws Exception {
        when(borradorService.cargar("ana", false)).thenReturn(new ResultadoCarga(2, 3, 1, 2, new ResumenHorario(8, 4, 1)));

        mockMvc.perform(post("/admin/horarios/cargar").with(user("ana").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/horarios"))
                .andExpect(flash().attribute("mensaje", "Horarios cargados en la app: 2 creados, 3 cambiados, 1 quitados. "
                        + "Entrenamientos actualizados: 8, borrados: 4, cancelados: 1. "
                        + "Los equipos recibirán el aviso en unos minutos."));
    }

    @Test
    void cargarConLaCasillaMarcadaLaPasaAlServicioYUnErrorVuelveALaVistaPrevia() throws Exception {
        when(borradorService.cargar("ana", true)).thenReturn(new ResultadoCarga(0, 1, 0, 1, ResumenHorario.NINGUNO));
        mockMvc.perform(post("/admin/horarios/cargar").with(user("ana").roles("ADMIN")).with(csrf())
                .param("sustituir", "on")).andExpect(redirectedUrl("/admin/horarios"));

        when(borradorService.cargar("ana", false))
                .thenThrow(new IllegalArgumentException("El borrador es de otra temporada: descártalo."));
        mockMvc.perform(post("/admin/horarios/cargar").with(user("ana").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/horarios/cargar"))
                .andExpect(flash().attribute("error", "El borrador es de otra temporada: descártalo."));
    }

    @Test
    void descartarVaciaElBorrador() throws Exception {
        mockMvc.perform(post("/admin/horarios/descartar").with(user("ana").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/horarios"))
                .andExpect(flash().attribute("mensaje", containsString("Borrador descartado")));

        verify(borradorService).descartar("ana");
    }

    // ---- permisos -------------------------------------------------------------------------------------------------------

    @Test
    void cargarYDescartarSoloSuperYAdmin() throws Exception {
        when(borradorService.comparar()).thenReturn(comparacion(false));
        when(borradorService.cargar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(new ResultadoCarga(0, 1, 0, 1, ResumenHorario.NINGUNO));

        for (String rol : List.of("SUPER", "ADMIN")) {
            mockMvc.perform(get("/admin/horarios/cargar").with(user("u").roles(rol))).andExpect(status().isOk());
            mockMvc.perform(post("/admin/horarios/cargar").with(user("u").roles(rol)).with(csrf()))
                    .andExpect(status().is3xxRedirection());
            mockMvc.perform(post("/admin/horarios/descartar").with(user("u").roles(rol)).with(csrf()))
                    .andExpect(status().is3xxRedirection());
        }

        mockMvc.perform(get("/admin/horarios/cargar").with(user("o").roles("OFICINA"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/horarios/cargar").with(user("o").roles("OFICINA")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/horarios/descartar").with(user("o").roles("OFICINA")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/horarios/guardar").with(user("o").roles("OFICINA")).with(csrf())
                .param("temporadaId", "5").param("diaSemana", "2").param("hora", "18:00"))
                .andExpect(status().isForbidden());
    }
}
