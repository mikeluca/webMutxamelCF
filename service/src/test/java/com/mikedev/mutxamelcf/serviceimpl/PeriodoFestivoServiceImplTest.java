package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.CategoriaEdadDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.model.CategoriaEdad;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@ExtendWith(MockitoExtension.class)
class PeriodoFestivoServiceImplTest {

    @Mock
    private PeriodoFestivoDao dao;
    @Mock
    private CategoriaEdadDao categoriaEdadDao;
    @Mock
    private TemporadaService temporadaService;
    @Mock
    private SesionEntrenamientoService sesiones;
    @Mock
    private EquipoGestionDao equipoGestionDao;
    @Mock
    private ComunicacionService comunicacionService;

    private final Map<Long, String> idiomasPorUsuario = new HashMap<>();
    private PeriodoFestivoServiceImpl service;

    private static final Long COORDINADOR = 1L;
    private static final Long TEMPORADA_ID = 5L;
    /** Lunes 7/12/2026. */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 7);
    private static final Clock RELOJ = Clock.fixed(HOY.atTime(12, 0).atZone(ZoneId.of("Europe/Madrid")).toInstant(),
            ZoneId.of("Europe/Madrid"));

    @BeforeEach
    void setUp() {
        service = new PeriodoFestivoServiceImpl(dao, categoriaEdadDao, temporadaService, sesiones, equipoGestionDao,
                comunicacionService, AvisosTest.TEXTOS, AvisosTest.idiomas(idiomasPorUsuario), RELOJ);

        TemporadaDTO temporada = new TemporadaDTO();
        temporada.setId(TEMPORADA_ID);
        temporada.setNombre("2026/2027");
        temporada.setFechaInicio(Date.valueOf("2026-08-01"));
        temporada.setFechaFin(Date.valueOf("2027-06-30"));
        lenient().when(temporadaService.obtenerTemporadaActiva()).thenReturn(temporada);
        lenient().when(temporadaService.obtenerPorId(TEMPORADA_ID)).thenReturn(temporada);
        lenient().when(equipoGestionDao.esAdminApp(COORDINADOR)).thenReturn(true);
        lenient().when(categoriaEdadDao.obtenerTodas()).thenReturn(List.of(new CategoriaEdad("Benjamín", 8, 9, 3),
                new CategoriaEdad("Alevín", 10, 11, 4), new CategoriaEdad("Infantil", 12, 13, 5)));
        lenient().when(dao.crear(any())).thenAnswer(i -> {
            PeriodoFestivo p = i.getArgument(0);
            p.setId(77L);
            return p;
        });
        lenient().when(sesiones.quitarPorFestivo(anyList(), any(), any(), any()))
                .thenReturn(SesionesQuitadasPorFestivo.NINGUNA);
    }

    private static PeriodoFestivoRequest request(String nombre, LocalDate inicio, LocalDate fin, Boolean todo,
            String... categorias) {
        PeriodoFestivoRequest r = new PeriodoFestivoRequest();
        r.setNombre(nombre);
        r.setFechaInicio(inicio);
        r.setFechaFin(fin);
        r.setTodoElClub(todo);
        r.setCategorias(List.of(categorias));
        return r;
    }

    private static PeriodoFestivoRequest navidad() {
        return request("Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), true);
    }

    private static PeriodoFestivo existente(long id, LocalDate inicio, LocalDate fin) {
        PeriodoFestivo p = new PeriodoFestivo();
        p.setId(id);
        p.setTemporadaId(TEMPORADA_ID);
        p.setNombre("Navidad");
        p.setFechaInicio(inicio);
        p.setFechaFin(fin);
        p.setTodoElClub(true);
        return p;
    }

    // ---------- validaciones ----------

    @Test
    void validaNombreFechasCategoriasDuracionYTemporada() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(" ", HOY, HOY, true)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nombre");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("x".repeat(101), HOY, HOY, true)))
                .hasMessageContaining("100");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("Navidad", null, HOY, true)))
                .hasMessageContaining("fechas");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("Navidad", HOY.plusDays(3), HOY, true)))
                .hasMessageContaining("anterior");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("Largo", HOY, HOY.plusDays(90), true)))
                .hasMessageContaining("90");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null,
                request("Fuera", LocalDate.of(2026, 7, 20), LocalDate.of(2026, 8, 5), true)))
                .hasMessageContaining("dentro de la temporada");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null,
                request("Fuera", LocalDate.of(2027, 6, 25), LocalDate.of(2027, 7, 5), true)))
                .hasMessageContaining("dentro de la temporada");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("Cat", HOY, HOY.plusDays(2), false)))
                .hasMessageContaining("al menos una categoría");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null,
                request("Cat", HOY, HOY.plusDays(2), false, "Prebenjamín")))
                .hasMessageContaining("Prebenjamín");

        verify(dao, never()).crear(any());
    }

    @Test
    void noventaDiasExactosSePermiten() {
        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null,
                request("Verano largo", HOY, HOY.plusDays(89), true));

        assertThat(r.periodo().dias()).isEqualTo(90);
    }

    @Test
    void sinIndicarTodoElClubSeEntiendeQueAfectaATodoElClub() {
        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null,
                request("Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), null));

        assertThat(r.periodo().todoElClub()).isTrue();
    }

    @Test
    void soloAdminAppDesdeLaAppYElPanelConSuUsuario() {
        // Un coordinador (esCoordinadorOAdmin true) tampoco: los festivos son solo de ADMIN_APP
        lenient().when(equipoGestionDao.esCoordinadorOAdmin(9L)).thenReturn(true);
        when(equipoGestionDao.esAdminApp(9L)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(9L, null, navidad())).isInstanceOf(SecurityException.class)
                .hasMessage("Los festivos los gestiona ahora el administrador de la app.");

        assertThatThrownBy(() -> service.eliminar(9L, null, 1L)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.actualizar(9L, null, 1L, navidad())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.crear(null, null, navidad())).isInstanceOf(SecurityException.class);
        assertThat(service.puedeGestionar(9L)).isFalse();
        assertThat(service.puedeGestionar(COORDINADOR)).isTrue();

        // El panel, con el usuario web, queda registrado en CREADO_POR_PANEL
        service.crear(null, "admin", navidad());

        ArgumentCaptor<PeriodoFestivo> captor = ArgumentCaptor.forClass(PeriodoFestivo.class);
        verify(dao).crear(captor.capture());
        assertThat(captor.getValue().getCreadoPorPanel()).isEqualTo("admin");
        assertThat(captor.getValue().getCreadoPorUsuarioAppId()).isNull();
    }

    // ---------- crear: quitar y avisar ----------

    @Test
    void crearQuitaLosEntrenamientosDeLosEquiposAfectadosYGuardaLasCategorias() {
        when(dao.obtenerEquiposAfectados(false, List.of("Alevín"))).thenReturn(List.of(10L, 11L));

        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null,
                request("Fiesta", LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8), false, "Alevín"));

        verify(sesiones).quitarPorFestivo(List.of(10L, 11L), LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8),
                "Fiesta");
        assertThat(r.periodo().categorias()).containsExactly("Alevín");
        assertThat(r.periodo().todoElClub()).isFalse();
    }

    @Test
    void crearAvisaUnaSolaVezPorEquipoSiAlgunaSesionQuitadaEraEnLosProximos7Dias() {
        LocalDate dentroDe3 = HOY.plusDays(3);

        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L, 11L));
        // El equipo 10 pierde 3 sesiones (una en 3 días); el 11 solo una dentro de 20 días: no se avisa
        when(sesiones.quitarPorFestivo(anyList(), any(), any(), any())).thenReturn(new SesionesQuitadasPorFestivo(3, 1,
                Map.of(10L, List.of(dentroDe3, HOY.plusDays(10), HOY.plusDays(17)), 11L, List.of(HOY.plusDays(20)))));
        when(equipoGestionDao.obtenerNombreEquipo(10L)).thenReturn("Alevín A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(10L)).thenReturn(List.of(100L, 101L));
        when(equipoGestionDao.obtenerUsuariosPorJugador(100L)).thenReturn(List.of(500L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(100L)).thenReturn(List.of(501L));
        when(equipoGestionDao.obtenerUsuariosPorJugador(101L)).thenReturn(List.of());
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(101L)).thenReturn(List.of(501L, 502L));

        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null,
                request("Navidad", HOY.plusDays(2), HOY.plusDays(20), true));

        assertThat(r.resumen().sesionesBorradas()).isEqualTo(3);
        assertThat(r.resumen().sesionesCanceladas()).isEqualTo(1);
        assertThat(r.resumen().equiposAvisados()).isEqualTo(1);

        // Una sola comunicación para el equipo (todos en castellano), sin repetir destinatarios
        ArgumentCaptor<Comunicacion> captor = ArgumentCaptor.forClass(Comunicacion.class);
        ArgumentCaptor<List<Long>> destinatarios = ArgumentCaptor.forClass(List.class);
        verify(comunicacionService, times(1)).crearPrivadaDelClub(captor.capture(), destinatarios.capture(), any());
        assertThat(destinatarios.getValue()).containsExactlyInAnyOrder(500L, 501L, 502L);
        assertThat(captor.getValue().getTitulo()).isEqualTo("Sin entrenamiento");
        assertThat(captor.getValue().getContenido())
                .isEqualTo("Alevín A: no hay entrenamiento del 09/12 al 27/12 (Navidad).");
        // Firma el club: nunca por un coordinador, ni por la vía normal con autor
        verify(comunicacionService, never()).crearPrivada(any(), any(), anyLong());
        verify(comunicacionService, never()).crearPrivada(any(), any(), anyLong(), any());
    }

    @Test
    void crearNoAvisaSiNingunaSesionQuitadaEraEnLosProximos7Dias() {
        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L));
        when(sesiones.quitarPorFestivo(anyList(), any(), any(), any())).thenReturn(
                new SesionesQuitadasPorFestivo(2, 0, Map.of(10L, List.of(HOY.plusDays(8), HOY.plusDays(15)))));

        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null,
                request("Navidad", HOY.plusDays(8), HOY.plusDays(20), true));

        assertThat(r.resumen().equiposAvisados()).isZero();
        verify(comunicacionService, never()).crearPrivadaDelClub(any(), any(), any());
    }

    @Test
    void elAvisoDeUnSoloDiaYElIdiomaDeCadaUsuario() {
        LocalDate dia = HOY.plusDays(1);

        idiomasPorUsuario.put(500L, "ca");
        idiomasPorUsuario.put(501L, "en");
        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L));
        when(sesiones.quitarPorFestivo(anyList(), any(), any(), any()))
                .thenReturn(new SesionesQuitadasPorFestivo(1, 0, Map.of(10L, List.of(dia))));
        when(equipoGestionDao.obtenerNombreEquipo(10L)).thenReturn("Alevín A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(10L)).thenReturn(List.of(100L));
        when(equipoGestionDao.obtenerUsuariosPorJugador(100L)).thenReturn(List.of(500L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(100L)).thenReturn(List.of(501L, 502L));

        service.crear(COORDINADOR, null, request("Inmaculada", dia, dia, true));

        ArgumentCaptor<Comunicacion> captor = ArgumentCaptor.forClass(Comunicacion.class);
        verify(comunicacionService, times(3)).crearPrivadaDelClub(captor.capture(), anyList(), any());
        assertThat(captor.getAllValues()).extracting(Comunicacion::getContenido).containsExactlyInAnyOrder(
                "Alevín A: no hay entrenamiento el 08/12 (Inmaculada).",
                "Alevín A: no hi ha entrenament el 08/12 (Inmaculada).",
                "Alevín A: there is no training on 08/12 (Inmaculada).");
    }

    // ---------- borrar y editar ----------

    @Test
    void borrarVuelveAGenerarLasFechasQueQuedanLibres() {
        PeriodoFestivo p = existente(77L, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6));

        when(dao.obtenerPorId(77L)).thenReturn(p);
        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L, 11L));
        when(sesiones.rellenarHuecos(List.of(10L, 11L), p.getFechaInicio(), p.getFechaFin())).thenReturn(12);

        PeriodoFestivoOperacionResponse r = service.eliminar(COORDINADOR, null, 77L);

        verify(dao).eliminar(77L);
        assertThat(r.periodo()).isNull();
        assertThat(r.resumen().sesionesRegeneradas()).isEqualTo(12);
        // Primero se borra el periodo y después se regenera, para que las fechas ya no cuenten como festivas
        org.mockito.InOrder orden = org.mockito.Mockito.inOrder(dao, sesiones);
        orden.verify(dao).eliminar(77L);
        orden.verify(sesiones).rellenarHuecos(anyList(), any(), any());
    }

    @Test
    void acortarUnFestivoRegeneraLasFechasQueSalenYQuitaLasQueEntran() {
        PeriodoFestivo antes = existente(77L, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6));

        when(dao.obtenerPorId(77L)).thenReturn(antes);
        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L));
        when(sesiones.rellenarHuecos(List.of(10L), antes.getFechaInicio(), antes.getFechaFin())).thenReturn(4);

        // Ahora de 22/12 a 31/12: salen del 1 al 6 de enero
        PeriodoFestivoOperacionResponse r = service.actualizar(COORDINADOR, null, 77L,
                request("Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 31), true));

        verify(dao).actualizar(any());
        // Entran las fechas nuevas (como al crear) y salen las antiguas (como al borrar)
        verify(sesiones).quitarPorFestivo(List.of(10L), LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 31),
                "Navidad");
        verify(sesiones).rellenarHuecos(List.of(10L), antes.getFechaInicio(), antes.getFechaFin());
        assertThat(r.resumen().sesionesRegeneradas()).isEqualTo(4);
        assertThat(r.periodo().fechaFin()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void editarUnPeriodoQueNoExisteDaError() {
        when(dao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.actualizar(COORDINADOR, null, 5L, navidad()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no existe");
    }

    // ---------- calendario, categorías y copia ----------

    @Test
    void losFestivosDeUnEquipoSeDevuelvenParaPintarlosYElNombreDeUnDia() {
        LocalDate desde = LocalDate.of(2026, 12, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 31);

        when(dao.obtenerQueAfectanAEquipo(10L, desde, hasta))
                .thenReturn(List.of(existente(1L, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6))));
        when(dao.obtenerQueAfectanAEquipo(10L, LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 25)))
                .thenReturn(List.of(existente(1L, LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6))));

        assertThat(service.festivosDeEquipo(10L, desde, hasta)).singleElement().satisfies(f -> {
            assertThat(f.nombre()).isEqualTo("Navidad");
            assertThat(f.fechaInicio()).isEqualTo(LocalDate.of(2026, 12, 22));
            assertThat(f.fechaFin()).isEqualTo(LocalDate.of(2027, 1, 6));
        });
        assertThat(service.nombreFestivo(10L, LocalDate.of(2026, 12, 25))).isEqualTo("Navidad");
        assertThat(service.nombreFestivo(10L, LocalDate.of(2026, 11, 3))).isNull();
    }

    @Test
    void lasCategoriasVanEnElOrdenDelClub() {
        assertThat(service.categorias()).containsExactly("Benjamín", "Alevín", "Infantil");
    }

    @Test
    void copiarDeLaTemporadaAnteriorProponeLasFechasUnAnoDespuesSinGuardarNada() {
        TemporadaDTO anterior = new TemporadaDTO();
        anterior.setId(4L);
        anterior.setFechaInicio(Date.valueOf("2025-08-01"));
        TemporadaDTO actual = temporadaService.obtenerTemporadaActiva();

        when(temporadaService.obtenerTodos()).thenReturn(List.of(actual, anterior));

        PeriodoFestivo semanaSanta = existente(3L, LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 6));
        semanaSanta.setNombre("Semana Santa");
        semanaSanta.setTodoElClub(false);
        semanaSanta.setCategorias(List.of("Alevín"));

        when(dao.obtenerPorTemporada(4L)).thenReturn(List.of(semanaSanta));

        List<PeriodoFestivoResponse> propuesta = service.proponerDeTemporadaAnterior(null);

        assertThat(propuesta).singleElement().satisfies(p -> {
            assertThat(p.id()).isNull();
            assertThat(p.temporadaId()).isEqualTo(TEMPORADA_ID);
            assertThat(p.nombre()).isEqualTo("Semana Santa");
            assertThat(p.fechaInicio()).isEqualTo(LocalDate.of(2027, 3, 30));
            assertThat(p.fechaFin()).isEqualTo(LocalDate.of(2027, 4, 6));
            assertThat(p.categorias()).containsExactly("Alevín");
        });
        verify(dao, never()).crear(any());
    }

    @Test
    void elAvisoLoFirmaElClubTambienSiElFestivoSeCreaDesdeElPanel() {
        LocalDate dia = HOY.plusDays(1);

        when(dao.obtenerEquiposAfectados(eq(true), any())).thenReturn(List.of(10L));
        when(sesiones.quitarPorFestivo(anyList(), any(), any(), any()))
                .thenReturn(new SesionesQuitadasPorFestivo(1, 0, Map.of(10L, List.of(dia))));
        when(equipoGestionDao.obtenerNombreEquipo(10L)).thenReturn("Alevín A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(10L)).thenReturn(List.of(100L));
        when(equipoGestionDao.obtenerUsuariosPorJugador(100L)).thenReturn(List.of(500L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(100L)).thenReturn(List.of());

        // Desde el panel: sin usuario de la app
        PeriodoFestivoOperacionResponse r = service.crear(null, "admin", request("Inmaculada", dia, dia, true));

        assertThat(r.resumen().equiposAvisados()).isEqualTo(1);
        verify(comunicacionService).crearPrivadaDelClub(any(Comunicacion.class), eq(List.of(500L)), any());
        verify(comunicacionService, never()).crearPrivada(any(), any(), anyLong());
        // Ya no se busca "el primer coordinador" para que figure como autor
        verify(equipoGestionDao, never()).obtenerCoordinadores();
    }
}
