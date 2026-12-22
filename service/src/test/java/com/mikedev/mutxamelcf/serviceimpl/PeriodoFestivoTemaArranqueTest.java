package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.CategoriaEdadDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.model.CategoriaEdad;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** Tema de arranque de la app y periodos «solo tema» (sql/2026-12-24_festivos_tema_arranque.sql). */
@ExtendWith(MockitoExtension.class)
class PeriodoFestivoTemaArranqueTest {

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
    private final AtomicReference<Instant> ahora = new AtomicReference<>();

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final Long COORDINADOR = 1L;
    private static final Long TEMPORADA_ID = 5L;
    private static final LocalDate HOY = LocalDate.of(2026, 12, 7);

    /** Un reloj que se puede mover. */
    private final Clock reloj = new Clock() {
        @Override
        public ZoneId getZone() {
            return MADRID;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(ahora.get(), zone);
        }

        @Override
        public Instant instant() {
            return ahora.get();
        }
    };

    @BeforeEach
    void setUp() {
        ahora.set(HOY.atTime(12, 0).atZone(MADRID).toInstant());

        service = new PeriodoFestivoServiceImpl(dao, categoriaEdadDao, temporadaService, sesiones, equipoGestionDao,
                comunicacionService, AvisosTest.TEXTOS, AvisosTest.idiomas(idiomasPorUsuario), reloj);

        TemporadaDTO temporada = new TemporadaDTO();
        temporada.setId(TEMPORADA_ID);
        temporada.setNombre("2026/2027");
        temporada.setFechaInicio(Date.valueOf("2026-08-01"));
        temporada.setFechaFin(Date.valueOf("2027-06-30"));
        lenient().when(temporadaService.obtenerTemporadaActiva()).thenReturn(temporada);
        lenient().when(temporadaService.obtenerPorId(TEMPORADA_ID)).thenReturn(temporada);
        lenient().when(equipoGestionDao.esCoordinadorOAdmin(COORDINADOR)).thenReturn(true);
        lenient().when(categoriaEdadDao.obtenerTodas()).thenReturn(List.of(new CategoriaEdad("Alevín", 10, 11, 4)));
        lenient().when(dao.crear(any())).thenAnswer(i -> {
            PeriodoFestivo p = i.getArgument(0);
            p.setId(77L);
            return p;
        });
        lenient().when(dao.obtenerEquiposAfectados(any(Boolean.class), any())).thenReturn(List.of(10L));
        lenient().when(sesiones.quitarPorFestivo(anyList(), any(), any(), any()))
                .thenReturn(SesionesQuitadasPorFestivo.NINGUNA);
    }

    private static PeriodoFestivoRequest request(boolean todo, String tema, Boolean soloTema, String... categorias) {
        PeriodoFestivoRequest r = new PeriodoFestivoRequest();
        r.setNombre("Cáncer de mama");
        r.setFechaInicio(LocalDate.of(2026, 12, 8));
        r.setFechaFin(LocalDate.of(2026, 12, 8));
        r.setTodoElClub(todo);
        r.setCategorias(List.of(categorias));
        r.setTemaArranque(tema);
        r.setSoloTema(soloTema);
        return r;
    }

    private static PeriodoFestivo existente(TemaArranque tema, boolean soloTema) {
        PeriodoFestivo p = new PeriodoFestivo();
        p.setId(9L);
        p.setTemporadaId(TEMPORADA_ID);
        p.setNombre("Cáncer de mama");
        p.setFechaInicio(LocalDate.of(2026, 12, 8));
        p.setFechaFin(LocalDate.of(2026, 12, 8));
        p.setTodoElClub(true);
        p.setTemaArranque(tema);
        p.setSoloTema(soloTema);
        return p;
    }

    // ---------- validaciones ----------

    @Test
    void unTemaConCategoriasConcretasDaError() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(false, "NAVIDAD", false, "Alevín")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El tema de arranque solo se puede poner en festivos de todo el club.");
        verify(dao, never()).crear(any());
    }

    @Test
    void soloTemaSinTemaDaError() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(true, null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Un periodo solo de tema necesita un tema de arranque.");
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(true, "", true)))
                .hasMessage("Un periodo solo de tema necesita un tema de arranque.");
    }

    @Test
    void unTemaDesconocidoDaError() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(true, "SAN_VALENTIN", false)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("SAN_VALENTIN");
    }

    @Test
    void losTemasRetiradosPascuaYHoguerasDanError() {
        for (String retirado : new String[] { "PASCUA", "HOGUERAS" }) {
            assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(true, retirado, false)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(retirado);
        }
    }

    @Test
    void guardaElTemaYSoloTema() {
        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null, request(true, "CANCER_MAMA", true));

        assertThat(r.periodo().temaArranque()).isEqualTo("CANCER_MAMA");
        assertThat(r.periodo().soloTema()).isTrue();
    }

    // ---------- solo tema no es un festivo ----------

    @Test
    void crearUnPeriodoSoloTemaNoQuitaEntrenamientosNiAvisa() {
        PeriodoFestivoOperacionResponse r = service.crear(COORDINADOR, null, request(true, "CANCER_MAMA", true));

        verify(sesiones, never()).quitarPorFestivo(anyList(), any(), any(), any());
        verify(comunicacionService, never()).crearPrivadaDelClub(any(), any(), any());
        assertThat(r.resumen().sesionesBorradas() + r.resumen().sesionesCanceladas() + r.resumen().equiposAvisados()
                + r.resumen().sesionesRegeneradas()).isZero();
    }

    @Test
    void borrarUnPeriodoSoloTemaNoRegeneraNada() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.CANCER_MAMA, true));

        service.eliminar(COORDINADOR, null, 9L);

        verify(sesiones, never()).rellenarHuecos(anyList(), any(), any());
    }

    @Test
    void pasarDeFestivoNormalASoloTemaRegeneraLosEntrenamientos() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.NAVIDAD, false));
        when(sesiones.rellenarHuecos(anyList(), any(), any())).thenReturn(3);

        PeriodoFestivoOperacionResponse r = service.actualizar(COORDINADOR, null, 9L,
                request(true, "NAVIDAD", true));

        verify(sesiones).rellenarHuecos(anyList(), any(), any());
        verify(sesiones, never()).quitarPorFestivo(anyList(), any(), any(), any());
        assertThat(r.resumen().sesionesRegeneradas()).isEqualTo(3);
    }

    @Test
    void pasarDeSoloTemaAFestivoNormalQuitaLosEntrenamientos() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.NAVIDAD, true));

        service.actualizar(COORDINADOR, null, 9L, request(true, "NAVIDAD", false));

        verify(sesiones).quitarPorFestivo(anyList(), any(), any(), any());
        verify(sesiones, never()).rellenarHuecos(anyList(), any(), any());
    }

    @Test
    void laListaDeLaAppNoIncluyeLosSoloTemaPeroLaDelPanelSi() {
        when(dao.obtenerPorTemporada(TEMPORADA_ID))
                .thenReturn(List.of(existente(TemaArranque.NAVIDAD, false), soloTemaConId(10L)));

        List<PeriodoFestivoResponse> app = service.listar(null, false);
        List<PeriodoFestivoResponse> panel = service.listar(null, true);

        assertThat(app).extracting(PeriodoFestivoResponse::id).containsExactly(9L);
        assertThat(panel).extracting(PeriodoFestivoResponse::id).containsExactly(9L, 10L);
    }

    private static PeriodoFestivo soloTemaConId(long id) {
        PeriodoFestivo p = existente(TemaArranque.CANCER_MAMA, true);
        p.setId(id);
        return p;
    }

    // ---------- compatibilidad con la app 1.0.18 ----------

    @Test
    void unaEdicionSinLosCamposConservaTemaYSoloTema() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.MOROS_CRISTIANS, true));

        PeriodoFestivoRequest sinCampos = new PeriodoFestivoRequest();
        sinCampos.setNombre("Moros i Cristians");
        sinCampos.setFechaInicio(LocalDate.of(2026, 12, 8));
        sinCampos.setFechaFin(LocalDate.of(2026, 12, 9));
        sinCampos.setTodoElClub(true);

        PeriodoFestivoOperacionResponse r = service.actualizar(COORDINADOR, null, 9L, sinCampos);

        assertThat(r.periodo().temaArranque()).isEqualTo("MOROS_CRISTIANS");
        assertThat(r.periodo().soloTema()).isTrue();
    }

    @Test
    void unaEdicionConLosCamposANullQuitaElTema() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.NAVIDAD, false));

        PeriodoFestivoOperacionResponse r = service.actualizar(COORDINADOR, null, 9L, request(true, null, false));

        assertThat(r.periodo().temaArranque()).isNull();
        assertThat(r.periodo().soloTema()).isFalse();
    }

    @Test
    void unaAppAntiguaQuePasaUnFestivoConTemaACategoriasLoDejaSinTema() {
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.NAVIDAD, false));

        PeriodoFestivoRequest sinCampos = new PeriodoFestivoRequest();
        sinCampos.setNombre("Navidad");
        sinCampos.setFechaInicio(LocalDate.of(2026, 12, 8));
        sinCampos.setFechaFin(LocalDate.of(2026, 12, 9));
        sinCampos.setTodoElClub(false);
        sinCampos.setCategorias(List.of("Alevín"));

        assertThat(service.actualizar(COORDINADOR, null, 9L, sinCampos).periodo().temaArranque()).isNull();
    }

    // ---------- tema activo y caché ----------

    private void haceTema(TemaArranque tema) {
        PeriodoFestivo p = existente(tema, false);
        p.setNombre("Navidad");
        p.setFechaInicio(LocalDate.of(2026, 12, 22));
        p.setFechaFin(LocalDate.of(2027, 1, 6));
        when(dao.obtenerTemaActivo(any())).thenReturn(p);
    }

    @Test
    void elTemaActivoDevuelveElTemaYElPeriodo() {
        haceTema(TemaArranque.NAVIDAD);

        TemaArranqueActivo activo = service.temaActivo(LocalDate.of(2026, 12, 25));

        assertThat(activo.tema()).isEqualTo(TemaArranque.NAVIDAD);
        assertThat(activo.nombrePeriodo()).isEqualTo("Navidad");
        assertThat(activo.fechaFin()).isEqualTo(LocalDate.of(2027, 1, 6));
        assertThat(service.temaActivo(null)).isNull();
    }

    @Test
    void sinPeriodoConTemaNoHayTemaActivo() {
        assertThat(service.temaActivo(HOY)).isNull();
        assertThat(service.temaActivoHoy()).isNull();
    }

    @Test
    void elTemaDeHoyUsaLaFechaDeMadridYSeCacheaUnosMinutos() {
        haceTema(TemaArranque.NAVIDAD);

        service.temaActivoHoy();
        service.temaActivoHoy();

        verify(dao, times(1)).obtenerTemaActivo(HOY);

        // Pasados los minutos de la caché se vuelve a consultar
        ahora.set(ahora.get().plusSeconds(PeriodoFestivoServiceImpl.CACHE_TEMA_MINUTOS * 60L + 1));
        service.temaActivoHoy();

        verify(dao, times(2)).obtenerTemaActivo(HOY);
    }

    @Test
    void laCacheNoPasaDeMedianoche() {
        haceTema(TemaArranque.NAVIDAD);

        ahora.set(HOY.atTime(23, 59).atZone(MADRID).toInstant());
        service.temaActivoHoy();
        ahora.set(HOY.plusDays(1).atTime(0, 1).atZone(MADRID).toInstant());
        service.temaActivoHoy();

        verify(dao).obtenerTemaActivo(HOY);
        verify(dao).obtenerTemaActivo(HOY.plusDays(1));
    }

    @Test
    void crearEditarYBorrarUnPeriodoVaciaLaCache() {
        haceTema(TemaArranque.NAVIDAD);
        when(dao.obtenerPorId(9L)).thenReturn(existente(TemaArranque.NAVIDAD, false));

        service.temaActivoHoy();
        service.crear(COORDINADOR, null, request(true, "CANCER_MAMA", true));
        service.temaActivoHoy();
        service.actualizar(COORDINADOR, null, 9L, request(true, "NAVIDAD", false));
        service.temaActivoHoy();
        service.eliminar(COORDINADOR, null, 9L);
        service.temaActivoHoy();

        verify(dao, times(4)).obtenerTemaActivo(HOY);
    }
}
