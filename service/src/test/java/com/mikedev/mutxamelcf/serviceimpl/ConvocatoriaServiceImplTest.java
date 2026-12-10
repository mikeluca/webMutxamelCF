package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaPartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.model.Convocatoria;
import com.mikedev.mutxamelcf.model.ConvocatoriaGuardarRequest;
import com.mikedev.mutxamelcf.model.ConvocatoriaResponse;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.service.ComunicacionService;

@ExtendWith(MockitoExtension.class)
class ConvocatoriaServiceImplTest {

    @Mock
    private ConvocatoriaDao convocatoriaDao;

    @Mock
    private ConvocatoriaJugadorDao convocatoriaJugadorDao;

    @Mock
    private EquipoGestionDao equipoGestionDao;

    @Mock
    private PartidoDao partidoDao;

    @Mock
    private com.mikedev.mutxamelcf.dao.TemporadaDao temporadaDao;

    @Mock
    private ComunicacionService comunicacionService;

    @Mock
    private JustificacionFaltaPartidoDao justificacionFaltaPartidoDao;

    private ConvocatoriaServiceImpl service;

    private static final Long USUARIO_ID = 1L;
    private static final Long EQUIPO_ID = 10L;
    private static final Long PARTIDO_ID = 20L;
    private static final Long JUGADOR_ID = 100L;

    @BeforeEach
    void setUp() {
        service = new ConvocatoriaServiceImpl(
                convocatoriaDao, convocatoriaJugadorDao, equipoGestionDao, partidoDao, comunicacionService,
                justificacionFaltaPartidoDao, temporadaDao,
                org.mockito.Mockito.mock(com.mikedev.mutxamelcf.service.InvitadosService.class),
                org.mockito.Mockito.mock(com.mikedev.mutxamelcf.dao.EquipacionDao.class),
                java.time.Clock.fixed(
                        java.time.LocalDate.of(2026, 10, 21).atTime(12, 0)
                                .atZone(java.time.ZoneId.of("Europe/Madrid")).toInstant(),
                        java.time.ZoneId.of("Europe/Madrid")), AvisosTest.TEXTOS, AvisosTest.idiomas());
    }

    private ConvocatoriaGuardarRequest requestValido() {
        ConvocatoriaGuardarRequest request = new ConvocatoriaGuardarRequest();
        request.setPartidoId(PARTIDO_ID);
        request.setHoraConvocatoria("16:00");
        request.setLugarConvocatoria("Vestuarios");
        request.setJugadoresIds(List.of(JUGADOR_ID));
        return request;
    }

    private Partido partidoValido() {
        Partido partido = new Partido();
        partido.setId(PARTIDO_ID);
        partido.setEquipoId(EQUIPO_ID);
        partido.setRival("Rival CF");
        partido.setCampo("Campo Municipal");
        partido.setHora("17:00");
        return partido;
    }

    @Test
    void crearConUsuarioInvalidoLanzaExcepcionSinConsultarNada() {
        assertThatThrownBy(() -> service.crear(null, requestValido()))
                .isInstanceOf(SecurityException.class);

        Mockito.verifyNoInteractions(convocatoriaDao, equipoGestionDao, partidoDao);
    }

    @Test
    void crearConPartidoInexistenteLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("partido no existe");
    }

    @Test
    void crearConEquipoInexistenteLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void crearSinPermisoParaGestionarElEquipoLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("permiso");
    }

    @Test
    void crearConEquipoSinJugadoresLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tiene jugadores");
    }

    @Test
    void crearBloqueaElPartidoAntesDeComprobarSiYaTieneConvocatoria() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(convocatoriaDao.existePorPartido(eq(PARTIDO_ID), isNull())).thenReturn(true);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class);

        var orden = Mockito.inOrder(partidoDao, convocatoriaDao);
        orden.verify(partidoDao).bloquearPorId(PARTIDO_ID);
        orden.verify(convocatoriaDao).existePorPartido(eq(PARTIDO_ID), isNull());
    }

    @Test
    void crearConConvocatoriaDuplicadaParaElMismoPartidoLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(convocatoriaDao.existePorPartido(eq(PARTIDO_ID), isNull())).thenReturn(true);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ya existe una convocatoria");

        verify(convocatoriaDao, never()).guardar(any());
    }

    @Test
    void crearConJugadorQueNoPerteneceAlEquipoLanzaExcepcion() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(999L));
        when(convocatoriaDao.existePorPartido(eq(PARTIDO_ID), isNull())).thenReturn(false);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("no pertenece al equipo");

        verify(convocatoriaDao, never()).guardar(any());
    }

    @Test
    void crearConDatosValidosGuardaLaConvocatoriaYSusJugadores() {
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(partidoValido());
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(convocatoriaDao.existePorPartido(eq(PARTIDO_ID), isNull())).thenReturn(false);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Equipo Alevin A");
        when(equipoGestionDao.obtenerNombreJugador(JUGADOR_ID)).thenReturn("Jugador Uno");
        when(equipoGestionDao.obtenerUsuariosPorJugador(JUGADOR_ID)).thenReturn(List.of());
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(JUGADOR_ID)).thenReturn(List.of());

        when(convocatoriaDao.guardar(any(Convocatoria.class))).thenAnswer(invocacion -> {
            Convocatoria convocatoria = invocacion.getArgument(0);
            convocatoria.setId(50L);
            return convocatoria;
        });

        when(convocatoriaJugadorDao.obtenerPorConvocatoria(50L)).thenReturn(List.of());

        ConvocatoriaResponse respuesta = service.crear(USUARIO_ID, requestValido());

        assertThat(respuesta.getId()).isEqualTo(50L);
        assertThat(respuesta.getEquipo()).isEqualTo("Equipo Alevin A");
        assertThat(respuesta.getPartidoId()).isEqualTo(PARTIDO_ID);
        assertThat(respuesta.getRival()).isEqualTo("Rival CF");
        assertThat(respuesta.getCampo()).isEqualTo("Campo Municipal");

        verify(convocatoriaDao).guardar(argThat(
                convocatoria -> convocatoria.getEquipoId().equals(EQUIPO_ID)
                        && convocatoria.getPartidoId().equals(PARTIDO_ID)));
        verify(convocatoriaJugadorDao).guardar(argThat(
                convocatoriaJugador -> convocatoriaJugador.getConvocatoriaId().equals(50L)
                        && convocatoriaJugador.getJugadorId().equals(JUGADOR_ID)));
        verify(comunicacionService, never()).crearPrivada(any(), any(), any());
    }

    @Test
    void eliminarSinPermisoNoBorraNada() {
        Convocatoria convocatoria = new Convocatoria();
        convocatoria.setId(50L);
        convocatoria.setEquipoId(EQUIPO_ID);

        when(convocatoriaDao.obtenerPorId(50L)).thenReturn(convocatoria);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.eliminar(USUARIO_ID, 50L))
                .isInstanceOf(SecurityException.class);

        verify(convocatoriaJugadorDao, never()).eliminarPorConvocatoria(anyLong());
        verify(convocatoriaDao, never()).eliminar(anyLong());
    }

    @Test
    void eliminarBorraPrimeroLosJugadoresYLuegoLaConvocatoria() {
        Convocatoria convocatoria = new Convocatoria();
        convocatoria.setId(50L);
        convocatoria.setEquipoId(EQUIPO_ID);

        when(convocatoriaDao.obtenerPorId(50L)).thenReturn(convocatoria);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);

        service.eliminar(USUARIO_ID, 50L);

        InOrder orden = Mockito.inOrder(convocatoriaJugadorDao, convocatoriaDao);
        orden.verify(convocatoriaJugadorDao).eliminarPorConvocatoria(50L);
        orden.verify(convocatoriaDao).eliminar(50L);
    }

    @Test
    void crearConElRivalRetiradoDa400ConSuMensajeYNoGuardaNada() {
        Partido retirado = partidoValido();
        retirado.setRival("C.D. Ejemplo (Retirado)");
        when(partidoDao.obtenerPorId(PARTIDO_ID)).thenReturn(retirado);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El rival se ha retirado: este partido no se juega.");

        Mockito.verify(convocatoriaDao, Mockito.never()).guardar(org.mockito.ArgumentMatchers.any());
    }
}
