package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoEstadisticaJugadorDao;
import com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;

/** Suspender un partido: permisos, errores 400, directo a medias, reactivación y aviso. */
class SuspensionPartidoServiceImplTest {

    private static final Long ENTRENADOR = 1L;
    private static final Long AJENO = 2L;
    private static final Long PARTIDO = 50L;
    private static final Long EQUIPO = 10L;
    private static final LocalDate DIA = LocalDate.of(2026, 11, 7);

    private PartidoDao partidoDao;
    private EquipoGestionDao gestion;
    private PartidoLiveEventoDao eventoDao;
    private PartidoEstadisticaJugadorDao estadisticaDao;
    private ComunicacionService comunicacion;
    private EstadisticasPublicasService estadisticas;
    private SuspensionPartidoServiceImpl service;
    private Partido partido;

    @BeforeEach
    void setUp() {
        partidoDao = mock(PartidoDao.class);
        gestion = mock(EquipoGestionDao.class);
        EquipoDao equipoDao = mock(EquipoDao.class);
        eventoDao = mock(PartidoLiveEventoDao.class);
        estadisticaDao = mock(PartidoEstadisticaJugadorDao.class);
        comunicacion = mock(ComunicacionService.class);
        estadisticas = mock(EstadisticasPublicasService.class);

        service = new SuspensionPartidoServiceImpl(partidoDao, gestion, equipoDao, eventoDao, estadisticaDao,
                mock(ConvocatoriaDao.class), mock(ConvocatoriaJugadorDao.class), comunicacion, estadisticas,
                AvisosTest.TEXTOS, AvisosTest.idiomas(),
                Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneId.of("Europe/Madrid")));

        partido = new Partido();
        partido.setId(PARTIDO);
        partido.setEquipoId(EQUIPO);
        partido.setRival("Rival CF");
        partido.setDia(Date.valueOf(DIA));

        Equipo equipo = new Equipo();
        equipo.setNombre("Cadete A");

        when(partidoDao.obtenerPorId(PARTIDO)).thenReturn(partido);
        when(equipoDao.obtenerEquipoPorId(EQUIPO)).thenReturn(equipo);
        when(gestion.puedeGestionarEquipo(ENTRENADOR, EQUIPO)).thenReturn(true);
        when(eventoDao.obtenerNoAnuladosPorPartido(PARTIDO)).thenReturn(List.of());
        when(gestion.obtenerJugadoresPorEquipo(EQUIPO)).thenReturn(List.of(100L));
        when(gestion.obtenerUsuariosPorJugador(100L)).thenReturn(List.of(7L));
        when(gestion.obtenerUsuariosFamiliaresPorJugador(100L)).thenReturn(List.of(8L, 7L));
        when(gestion.obtenerEntrenadoresPorEquipo(EQUIPO)).thenReturn(List.of(ENTRENADOR, 9L));
    }

    private static PartidoLiveEvento evento(long id, String tipo) {
        PartidoLiveEvento e = new PartidoLiveEvento();
        e.setId(id);
        e.setTipo(tipo);
        return e;
    }

    @Test
    void sinPermisoNoSuspende() {
        assertThatThrownBy(() -> service.suspender(AJENO, PARTIDO, null, false)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.suspender(null, PARTIDO, null, false)).isInstanceOf(SecurityException.class);
        verify(partidoDao, never()).suspender(anyLong(), any(), any());
    }

    @Test
    void marcaConMotivoRecortadoYVacioEsNulo() {
        Partido p = service.suspender(ENTRENADOR, PARTIDO, "  Campo impracticable ", false);

        assertThat(p.isSuspendido()).isTrue();
        assertThat(p.getMotivoSuspension()).isEqualTo("Campo impracticable");
        verify(partidoDao).suspender(eq(PARTIDO), eq("Campo impracticable"), any());

        partido.setSuspendido(false);
        service.suspender(ENTRENADOR, PARTIDO, "   ", false);
        verify(partidoDao).suspender(eq(PARTIDO), eq(null), any());
    }

    @Test
    void motivoDeMasDe200CaracteresDa400() {
        assertThatThrownBy(() -> service.suspender(ENTRENADOR, PARTIDO, "x".repeat(201), false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void canceladoRivalRetiradoOConResultadoDan400() {
        partido.setCancelado(true);
        assertThatThrownBy(() -> service.suspender(ENTRENADOR, PARTIDO, null, false))
                .isInstanceOf(IllegalArgumentException.class);

        partido.setCancelado(false);
        partido.setRival("RETIRADO");
        assertThatThrownBy(() -> service.suspender(ENTRENADOR, PARTIDO, null, false))
                .isInstanceOf(IllegalArgumentException.class);

        partido.setRival("Rival CF");
        partido.setGolesFavor(2);
        partido.setGolesContra(1);
        partido.setResultado("2-1");
        assertThatThrownBy(() -> service.suspender(ENTRENADOR, PARTIDO, null, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Este partido ya tiene resultado. Bórralo antes de marcarlo como suspendido.");
        verify(partidoDao, never()).suspender(anyLong(), any(), any());
    }

    @Test
    void directoTerminadoDa400() {
        when(eventoDao.obtenerNoAnuladosPorPartido(PARTIDO))
                .thenReturn(List.of(evento(1, PartidoLiveEvento.INICIO), evento(2, PartidoLiveEvento.FINAL)));

        assertThatThrownBy(() -> service.suspender(ENTRENADOR, PARTIDO, null, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void directoAMediasSeSuspendeYLimpiaElMarcadorSinBorrarEventos() {
        partido.setGolesFavor(1);
        partido.setGolesContra(0);
        partido.setResultado("1-0");
        when(eventoDao.obtenerNoAnuladosPorPartido(PARTIDO)).thenReturn(List.of(evento(1, PartidoLiveEvento.INICIO)));

        Partido p = service.suspender(ENTRENADOR, PARTIDO, null, false);

        assertThat(p.getGolesFavor()).isNull();
        assertThat(p.getGolesContra()).isNull();
        assertThat(p.getResultado()).isNull();
        verify(partidoDao).suspender(eq(PARTIDO), eq(null), any());
        verify(eventoDao, never()).anular(anyLong(), any());
        verify(estadisticas).vaciarCache();
    }

    @Test
    void avisoSoloSiAvisarYSinDuplicadosNiAutor() {
        service.suspender(ENTRENADOR, PARTIDO, null, false);
        verify(comunicacion, never()).crearPrivadaDelClub(any(), anyList(), any());

        partido.setSuspendido(false);
        service.suspender(ENTRENADOR, PARTIDO, "Lluvia", true);

        ArgumentCaptor<Comunicacion> com = ArgumentCaptor.forClass(Comunicacion.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Long>> ids = ArgumentCaptor.forClass(List.class);
        verify(comunicacion).crearPrivadaDelClub(com.capture(), ids.capture(), any());

        assertThat(ids.getValue()).containsExactlyInAnyOrder(7L, 8L, 9L);
        assertThat(com.getValue().getTitulo()).isEqualTo("Partido suspendido");
        assertThat(com.getValue().getContenido()).contains("Cadete A").contains("Rival CF").contains("Lluvia");
    }

    @Test
    void quitarAMano() {
        partido.setSuspendido(true);
        partido.setMotivoSuspension("x");

        Partido p = service.quitarSuspension(ENTRENADOR, PARTIDO);

        assertThat(p.isSuspendido()).isFalse();
        assertThat(p.getMotivoSuspension()).isNull();
        verify(partidoDao).quitarSuspension(PARTIDO);
        assertThatThrownBy(() -> service.quitarSuspension(AJENO, PARTIDO)).isInstanceOf(SecurityException.class);
    }

    @Test
    void cambioDeHoraNoReactivaPeroCambioDeDiaSi() {
        partido.setSuspendido(true);

        assertThat(service.reactivarSiProcede(partido, DIA, DIA, false)).isFalse();
        assertThat(partido.isSuspendido()).isTrue();
        verify(partidoDao, never()).quitarSuspension(anyLong());

        assertThat(service.reactivarSiProcede(partido, DIA, DIA.plusDays(7), false)).isTrue();
        assertThat(partido.isSuspendido()).isFalse();
        verify(partidoDao).quitarSuspension(PARTIDO);
        verify(partidoDao).actualizarAvisoResultadoEnviado(PARTIDO, false);
    }

    @Test
    void cambioDeDiaAnulaLosEventosDelDirectoYRecalcula() {
        partido.setSuspendido(true);
        when(eventoDao.obtenerNoAnuladosPorPartido(PARTIDO))
                .thenReturn(List.of(evento(1, PartidoLiveEvento.INICIO), evento(2, PartidoLiveEvento.GOL_FAVOR)));
        when(eventoDao.anular(anyLong(), any())).thenReturn(1);

        service.reactivarSiProcede(partido, DIA, DIA.plusDays(1), false);

        verify(eventoDao).anular(eq(1L), any());
        verify(eventoDao).anular(eq(2L), any());
        verify(estadisticaDao).eliminarPorPartido(PARTIDO);
    }

    @Test
    void ponerResultadoQuitaLaSuspensionSinTocarElDirecto() {
        partido.setSuspendido(true);

        assertThat(service.reactivarSiProcede(partido, DIA, DIA, true)).isTrue();

        verify(partidoDao).quitarSuspension(PARTIDO);
        verify(eventoDao, never()).anular(anyLong(), any());
        verify(partidoDao, never()).actualizarAvisoResultadoEnviado(anyLong(), anyBoolean());
    }

    @Test
    void ponerResultadoConElDirectoAMediasAnulaSusEventosSinTocarAvisoNiEstadisticas() {
        partido.setSuspendido(true);
        when(eventoDao.obtenerNoAnuladosPorPartido(PARTIDO))
                .thenReturn(List.of(evento(1, PartidoLiveEvento.INICIO), evento(2, PartidoLiveEvento.GOL_FAVOR)));
        when(eventoDao.anular(anyLong(), any())).thenReturn(1);

        assertThat(service.reactivarSiProcede(partido, DIA, DIA, true)).isTrue();

        verify(eventoDao).anular(eq(1L), any());
        verify(eventoDao).anular(eq(2L), any());
        verify(estadisticas).vaciarCache();
        verify(estadisticaDao, never()).eliminarPorPartido(anyLong());
        verify(partidoDao, never()).actualizarAvisoResultadoEnviado(anyLong(), anyBoolean());
    }

    @Test
    void quitarAManoConservaLosEventosDelDirecto() {
        partido.setSuspendido(true);

        service.quitarSuspension(ENTRENADOR, PARTIDO);

        verify(eventoDao, never()).anular(anyLong(), any());
        verify(estadisticas, never()).vaciarCache();
    }

    @Test
    void unPartidoNoSuspendidoNoSeToca() {
        assertThat(service.reactivarSiProcede(partido, DIA, DIA.plusDays(3), true)).isFalse();
        verify(partidoDao, never()).quitarSuspension(anyLong());
    }
}
