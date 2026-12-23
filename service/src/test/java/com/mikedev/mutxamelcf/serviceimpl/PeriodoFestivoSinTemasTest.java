package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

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
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/**
 * Los temas ya no son de los festivos (docs/temas-app.md). Compatibilidad con la app 1.0.19: sin tema funciona como
 * siempre; con tema o «solo tema» recibe un 400 y no se guarda nada.
 */
@ExtendWith(MockitoExtension.class)
class PeriodoFestivoSinTemasTest {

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

    private PeriodoFestivoServiceImpl service;

    private static final Long COORDINADOR = 1L;
    private static final Long TEMPORADA_ID = 5L;

    @BeforeEach
    void setUp() {
        service = new PeriodoFestivoServiceImpl(dao, categoriaEdadDao, temporadaService, sesiones, equipoGestionDao,
                comunicacionService, AvisosTest.TEXTOS, AvisosTest.idiomas(Map.of()),
                Clock.fixed(Instant.parse("2026-12-07T11:00:00Z"), ZoneId.of("Europe/Madrid")));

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

    private static PeriodoFestivoRequest request(String tema, Boolean soloTema) {
        PeriodoFestivoRequest r = new PeriodoFestivoRequest();
        r.setNombre("Navidad");
        r.setFechaInicio(LocalDate.of(2026, 12, 22));
        r.setFechaFin(LocalDate.of(2027, 1, 6));
        r.setTodoElClub(true);
        r.setTemaArranque(tema);
        r.setSoloTema(soloTema);
        return r;
    }

    @Test
    void sinTemaSeCreaComoSiempreYLaRespuestaLlevaLosCamposViejosVacios() {
        PeriodoFestivoOperacionResponse resultado = service.crear(COORDINADOR, null, request(null, null));

        assertThat(resultado.periodo().id()).isEqualTo(77L);
        assertThat(resultado.periodo().temaArranque()).isNull();
        assertThat(resultado.periodo().soloTema()).isFalse();
        verify(sesiones).quitarPorFestivo(anyList(), any(), any(), any());
    }

    @Test
    void conLosCamposVaciosOFalsosTambienFunciona() {
        service.crear(COORDINADOR, null, request("", false));
        service.crear(COORDINADOR, null, request("  ", Boolean.FALSE));

        verify(dao, org.mockito.Mockito.times(2)).crear(any());
    }

    @Test
    void conTemaDaErrorYNoGuardaNada() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("NAVIDAD", false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Los temas se gestionan ahora en Administración → Temas. Actualiza la app.");

        verify(dao, never()).crear(any());
        verify(sesiones, never()).quitarPorFestivo(anyList(), any(), any(), any());
    }

    @Test
    void conSoloTemaATrueDaErrorAunqueNoHayaTema() {
        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request(null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Administración → Temas");

        verify(dao, never()).crear(any());
    }

    @Test
    void editarConTemaTambienDaError() {
        PeriodoFestivo existente = new PeriodoFestivo();
        existente.setId(9L);
        existente.setTemporadaId(TEMPORADA_ID);
        existente.setNombre("Navidad");
        existente.setFechaInicio(LocalDate.of(2026, 12, 22));
        existente.setFechaFin(LocalDate.of(2027, 1, 6));
        org.mockito.Mockito.when(dao.obtenerPorId(9L)).thenReturn(existente);

        assertThatThrownBy(() -> service.actualizar(COORDINADOR, null, 9L, request("REYES", null)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(dao, never()).actualizar(any());
    }
}
