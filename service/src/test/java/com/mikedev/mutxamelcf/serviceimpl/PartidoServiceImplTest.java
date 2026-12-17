package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.DescansoEquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.model.Convocatoria;
import com.mikedev.mutxamelcf.model.ConvocatoriaJugador;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.PartidoDTO;
import com.mikedev.mutxamelcf.model.PartidoGuardarRequest;
import com.mikedev.mutxamelcf.model.ResultadoDTO;
import com.mikedev.mutxamelcf.service.ClubRivalService;

@ExtendWith(MockitoExtension.class)
class PartidoServiceImplTest {

    @Mock
    private PartidoDao partidoDao;

    @Mock
    private com.mikedev.mutxamelcf.dao.TemporadaDao temporadaDao;

    @Mock
    private EquipoGestionDao equipoGestionDao;

    @Mock
    private EquipoDao equipoDao;

    @Mock
    private ConvocatoriaDao convocatoriaDao;

    @Mock
    private ConvocatoriaJugadorDao convocatoriaJugadorDao;

    @Mock
    private DescansoEquipoDao descansoEquipoDao;

    @Mock
    private com.mikedev.mutxamelcf.dao.JustificacionFaltaPartidoDao justificacionFaltaPartidoDao;

    @Mock
    private com.mikedev.mutxamelcf.service.InvitadosService invitadosService;

    @Mock
    private com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao eventoDao;

    @Mock
    private com.mikedev.mutxamelcf.service.ConvocatoriaService convocatoriaService;

    private PartidoServiceImpl service;

    @BeforeEach
    void setUp() {
        // Sin datos asociados, salvo que un test diga otra cosa.
        org.mockito.Mockito.lenient().when(partidoDao.resumenBorrado(any()))
                .thenReturn(new com.mikedev.mutxamelcf.model.ResumenBorradoPartido(null, 0, 0, 0, 0));

        service = new PartidoServiceImpl(
                partidoDao, equipoGestionDao, equipoDao, convocatoriaDao, convocatoriaJugadorDao,
                descansoEquipoDao, justificacionFaltaPartidoDao, temporadaDao,
                invitadosService, eventoDao, convocatoriaService, AvisosTest.TEXTOS,
                java.time.Clock.systemDefaultZone());
    }

    private static PartidoGuardarRequest requestValido() {
        return new PartidoGuardarRequest(1L, "Rival CF", LocalDate.of(2026, 3, 1), "18:00", "Campo Municipal", null);
    }

    private static Equipo equipo(Long id) {
        Equipo equipo = new Equipo();
        equipo.setId(id);
        equipo.setNombre("Senior A");
        equipo.setCategoria("SENIOR");
        equipo.setDeporte("F");
        return equipo;
    }

    private static Equipo equipoConCategoria(Long id, String categoria) {
        Equipo equipo = equipo(id);
        equipo.setCategoria(categoria);
        return equipo;
    }

    // ---------- crear ----------

    @Test
    void crearLanzaExcepcionSiElUsuarioNoEstaAutenticado() {
        assertThatThrownBy(() -> service.crear(null, requestValido())).isInstanceOf(SecurityException.class);
    }

    @Test
    void crearLanzaExcepcionSiFaltaLaPeticion() {
        assertThatThrownBy(() -> service.crear(1L, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void crearLanzaExcepcionSiFaltaElEquipo() {
        PartidoGuardarRequest request = new PartidoGuardarRequest(null, "Rival CF", null, null, null, null);

        assertThatThrownBy(() -> service.crear(1L, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("equipo es obligatorio");
    }

    @Test
    void crearLanzaExcepcionSiFaltaElRival() {
        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "  ", null, null, null, null);

        assertThatThrownBy(() -> service.crear(1L, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rival es obligatorio");
    }

    @Test
    void crearLanzaExcepcionSiElResultadoTieneFormatoInvalido() {
        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, "no-valido");

        assertThatThrownBy(() -> service.crear(1L, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("resultado");
    }

    @Test
    void crearLanzaExcepcionSiElEquipoNoExiste() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(1L, requestValido())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("equipo no existe");
    }

    @Test
    void crearLanzaExcepcionSiElUsuarioNoPuedeGestionarElEquipo() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(1L, requestValido())).isInstanceOf(SecurityException.class);
    }

    @Test
    void crearGuardaElPartidoYDevuelveElDTO() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(equipoDao.obtenerEquipoPorId(1L)).thenReturn(equipo(1L));

        Partido guardado = new Partido();
        guardado.setId(5L);
        guardado.setEquipoId(1L);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> {
            Partido partido = invocation.getArgument(0);
            partido.setId(5L);
            return partido;
        });

        PartidoDTO resultado = service.crear(1L, requestValido());

        assertThat(resultado.getId()).isEqualTo(5L);
        assertThat(resultado.getEquipo()).isEqualTo("Senior A");
        assertThat(resultado.getRival()).isEqualTo("Rival CF");
        assertThat(resultado.getDiaFormateado()).isEqualTo("01/03/2026");
    }

    @Test
    void crearInformaEnCasaElsOmsSegunElCampo() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Local por defecto: "Campo Municipal" no es Els Oms
        assertThat(service.crear(1L, requestValido()).isLocal()).isTrue();
        assertThat(service.crear(1L, requestValido()).isEnCasaElsOms()).isFalse();

        PartidoGuardarRequest elsOms = new PartidoGuardarRequest(1L, "Rival CF", LocalDate.of(2026, 3, 1), "18:00",
                "Camp Municipal Els Oms", null);
        assertThat(service.crear(1L, elsOms).isEnCasaElsOms()).isTrue();
    }

    @Test
    void crearAceptaResultadoConFormatoValido() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, "2-1");

        PartidoDTO resultado = service.crear(1L, request);

        assertThat(resultado.getResultado()).isEqualTo("2-1");
    }

    // ---------- tipo ----------

    @Test
    void crearLanzaExcepcionSiElTipoNoEsValido() {
        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, null,
                "INVENTADO");

        assertThatThrownBy(() -> service.crear(1L, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AMISTOSO, LIGA, COPA o TORNEO");

        verify(partidoDao, never()).crear(any());
    }

    @Test
    void crearAsignaLigaPorDefectoSiElTipoNoViene() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PartidoDTO resultado = service.crear(1L, requestValido());

        assertThat(resultado.getTipo()).isEqualTo("LIGA");
    }

    @Test
    void crearAsignaLigaPorDefectoSiElTipoVieneEnBlanco() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, null, "   ");

        PartidoDTO resultado = service.crear(1L, request);

        assertThat(resultado.getTipo()).isEqualTo("LIGA");
    }

    @Test
    void crearNormalizaElTipoAMayusculas() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, null, "copa");

        PartidoDTO resultado = service.crear(1L, request);

        assertThat(resultado.getTipo()).isEqualTo("COPA");
    }

    @Test
    void crearComoAdminLanzaExcepcionSiElTipoNoEsValido() {
        PartidoGuardarRequest request = new PartidoGuardarRequest(1L, "Rival CF", null, null, null, null, "TORNEOS");

        assertThatThrownBy(() -> service.crearComoAdmin(request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AMISTOSO, LIGA, COPA o TORNEO");
    }

    @Test
    void crearPermiteCrearSiNoHayPartidosPreviosDelEquipo() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of());
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.crear(1L, requestValido())).isNotNull();
    }

    @Test
    void crearPermiteCrearSiElUltimoPartidoTieneResultado() {
        Partido anterior = new Partido();
        anterior.setResultado("1-0");

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(anterior));
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.crear(1L, requestValido())).isNotNull();
    }

    @Test
    void crearRechazaSiElUltimoPartidoNoTieneResultado() {
        Partido anterior = new Partido();
        anterior.setResultado(null);

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(anterior));

        assertThatThrownBy(() -> service.crear(1L, requestValido())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tenga el resultado puesto");

        verify(partidoDao, never()).crear(any());
    }

    @Test
    void crearRechazaSiElUltimoPartidoTieneResultadoEnBlanco() {
        Partido anterior = new Partido();
        anterior.setResultado("  ");

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(anterior));

        assertThatThrownBy(() -> service.crear(1L, requestValido())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void crearComoAdminRechazaSiElUltimoPartidoNoTieneResultado() {
        Partido anterior = new Partido();
        anterior.setResultado(null);

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(anterior));

        assertThatThrownBy(() -> service.crearComoAdmin(requestValido())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tenga el resultado puesto");

        verify(partidoDao, never()).crear(any());
    }

    @Test
    void crearComoAdminPermiteCrearSiElUltimoPartidoTieneResultado() {
        Partido anterior = new Partido();
        anterior.setResultado("1-0");

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(anterior));
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.crearComoAdmin(requestValido())).isNotNull();
    }

    // ---------- actualizar ----------

    @Test
    void actualizarLanzaExcepcionSiElUsuarioNoEstaAutenticado() {
        assertThatThrownBy(() -> service.actualizar(null, 5L, requestValido()))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void actualizarLanzaExcepcionSiFaltaElId() {
        assertThatThrownBy(() -> service.actualizar(1L, null, requestValido()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void actualizarLanzaExcepcionSiElPartidoNoExiste() {
        when(partidoDao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.actualizar(1L, 5L, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void actualizarLanzaExcepcionSiCambiaElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(2L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);

        assertThatThrownBy(() -> service.actualizar(1L, 5L, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cambiar el equipo");
    }

    @Test
    void actualizarLanzaExcepcionSiElUsuarioNoPuedeGestionarElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.actualizar(1L, 5L, requestValido()))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void actualizarModificaLosCamposYFijaElUsuarioQueActualiza() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(equipoDao.obtenerEquipoPorId(1L)).thenReturn(equipo(1L));

        PartidoDTO resultado = service.actualizar(1L, 5L, requestValido());

        assertThat(resultado.getRival()).isEqualTo("Rival CF");
        assertThat(existente.getUsuarioActualizoId()).isEqualTo(1L);
        assertThat(existente.getFechaActualizacion()).isNotNull();
        verify(partidoDao).actualizar(existente);
    }

    // ---------- crearComoAdmin ----------

    @Test
    void crearComoAdminNoCompruebaPermisosDeGestion() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.crearComoAdmin(requestValido());

        verify(equipoGestionDao, never()).puedeGestionarEquipo(any(), any());
    }

    @Test
    void crearComoAdminLanzaExcepcionSiElEquipoNoExiste() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.crearComoAdmin(requestValido()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void crearComoAdminLanzaExcepcionSiFaltaLaPeticion() {
        assertThatThrownBy(() -> service.crearComoAdmin(null)).isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- actualizarComoAdmin ----------

    @Test
    void actualizarComoAdminNoCompruebaPermisosDeGestion() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);

        service.actualizarComoAdmin(5L, requestValido());

        verify(equipoGestionDao, never()).puedeGestionarEquipo(any(), any());
        assertThat(existente.getUsuarioActualizoId()).isNull();
    }

    @Test
    void actualizarComoAdminLanzaExcepcionSiElPartidoNoExiste() {
        when(partidoDao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.actualizarComoAdmin(5L, requestValido()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void actualizarComoAdminLanzaExcepcionSiFaltaElId() {
        assertThatThrownBy(() -> service.actualizarComoAdmin(null, requestValido()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void actualizarComoAdminLanzaExcepcionSiCambiaElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(2L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);

        assertThatThrownBy(() -> service.actualizarComoAdmin(5L, requestValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cambiar el equipo");
    }

    // ---------- eliminar ----------

    @Test
    void eliminarLanzaExcepcionSiElUsuarioNoEstaAutenticado() {
        assertThatThrownBy(() -> service.eliminar(null, 5L)).isInstanceOf(SecurityException.class);
    }

    @Test
    void eliminarLanzaExcepcionSiFaltaElId() {
        assertThatThrownBy(() -> service.eliminar(1L, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void eliminarLanzaExcepcionSiElPartidoNoExiste() {
        when(partidoDao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.eliminar(1L, 5L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void eliminarLanzaExcepcionSiElUsuarioNoPuedeGestionarElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.eliminar(1L, 5L)).isInstanceOf(SecurityException.class);

        verify(partidoDao, never()).eliminar(any());
    }

    @Test
    void eliminarBorraElPartidoCuandoElUsuarioPuedeGestionarElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);

        service.eliminar(1L, 5L);

        verify(partidoDao).eliminar(5L);
    }

    @Test
    void eliminarComoAdminLanzaExcepcionSiFaltaElId() {
        assertThatThrownBy(() -> service.eliminarComoAdmin(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void eliminarComoAdminLanzaExcepcionSiElPartidoNoExiste() {
        when(partidoDao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.eliminarComoAdmin(5L)).isInstanceOf(IllegalArgumentException.class);

        verify(partidoDao, never()).eliminar(any());
    }

    // ---------- cancelar ----------

    @Test
    void cancelarLanzaExcepcionSiElUsuarioNoEstaAutenticado() {
        assertThatThrownBy(() -> service.cancelar(null, 5L)).isInstanceOf(SecurityException.class);
    }

    @Test
    void cancelarLanzaExcepcionSiFaltaElId() {
        assertThatThrownBy(() -> service.cancelar(1L, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cancelarLanzaExcepcionSiElPartidoNoExiste() {
        when(partidoDao.obtenerPorId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.cancelar(1L, 5L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cancelarLanzaExcepcionSiElUsuarioNoPuedeGestionarElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.cancelar(1L, 5L)).isInstanceOf(SecurityException.class);

        verify(partidoDao, never()).cancelar(any());
    }

    @Test
    void cancelarMarcaElPartidoComoCanceladoCuandoElUsuarioPuedeGestionarElEquipo() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);

        service.cancelar(1L, 5L);

        verify(partidoDao).cancelar(5L);
    }

    // ---------- obtenerPorEquipoYRangoFechas ----------

    @Test
    void obtenerPorEquipoYRangoFechasDelegaEnElDaoYMapeaElCampoCancelado() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        partido.setCancelado(true);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));

        List<PartidoDTO> resultado = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).isCancelado()).isTrue();
    }

    @Test
    void obtenerPorEquipoYRangoFechasConJugadorIdDejaConvocadoNuloSiElPartidoNoTieneConvocatoria() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));
        when(convocatoriaDao.obtenerPorPartidoId(1L)).thenReturn(null);

        List<PartidoDTO> resultado = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);

        assertThat(resultado.get(0).getConvocado()).isNull();
    }

    @Test
    void obtenerPorEquipoYRangoFechasConJugadorIdMarcaConvocadoTrueSiEstaEnLaConvocatoria() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        com.mikedev.mutxamelcf.model.Convocatoria convocatoria = new com.mikedev.mutxamelcf.model.Convocatoria();
        convocatoria.setId(200L);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));
        when(convocatoriaDao.obtenerPorPartidoId(1L)).thenReturn(convocatoria);
        when(convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(200L, 40L))
                .thenReturn(new com.mikedev.mutxamelcf.model.ConvocatoriaJugador());

        List<PartidoDTO> resultado = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);

        assertThat(resultado.get(0).getConvocado()).isTrue();
    }

    @Test
    void obtenerPorEquipoYRangoFechasConJugadorIdMarcaConvocadoFalseSiNoEstaEnLaConvocatoria() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        com.mikedev.mutxamelcf.model.Convocatoria convocatoria = new com.mikedev.mutxamelcf.model.Convocatoria();
        convocatoria.setId(200L);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));
        when(convocatoriaDao.obtenerPorPartidoId(1L)).thenReturn(convocatoria);
        when(convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(200L, 40L)).thenReturn(null);

        List<PartidoDTO> resultado = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);

        assertThat(resultado.get(0).getConvocado()).isFalse();
    }

    @Test
    void obtenerPorEquipoYRangoFechasSinJugadorIdNoConsultaConvocatorias() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));

        List<PartidoDTO> resultado = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta, null);

        assertThat(resultado.get(0).getConvocado()).isNull();
        verify(convocatoriaDao, never()).obtenerPorPartidoId(any());
    }

    @Test
    void eliminarComoAdminBorraElPartidoSinComprobarPermisos() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);

        service.eliminarComoAdmin(5L);

        verify(partidoDao).eliminar(5L);
        verify(equipoGestionDao, never()).puedeGestionarEquipo(any(), any());
    }

    // ---------- lecturas ----------

    @Test
    void obtenerUltimosPorEquipoDelegaEnElDao() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        when(partidoDao.obtenerUltimosPorEquipo(1L, 5)).thenReturn(List.of(partido));

        List<PartidoDTO> resultado = service.obtenerUltimosPorEquipo(1L, 5);

        assertThat(resultado).hasSize(1);
    }

    @Test
    void obtenerUltimosPorEquipoNombreDevuelveVacioSiNoExisteElEquipo() {
        when(equipoDao.obtenerEquipoPorNombre("Senior A")).thenReturn(null);

        assertThat(service.obtenerUltimosPorEquipoNombre("Senior A", 5)).isEmpty();
    }

    @Test
    void obtenerUltimosPorEquipoNombreResuelveElEquipoPorNombre() {
        when(equipoDao.obtenerEquipoPorNombre("Senior A")).thenReturn(equipo(1L));

        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        when(partidoDao.obtenerUltimosPorEquipo(1L, 5)).thenReturn(List.of(partido));

        List<PartidoDTO> resultado = service.obtenerUltimosPorEquipoNombre("Senior A", 5);

        assertThat(resultado).hasSize(1);
    }

    @Test
    void obtenerPorEquipoDevuelveElHistoricoCompleto() {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(partido));

        assertThat(service.obtenerPorEquipo(1L)).hasSize(1);
    }

    @Test
    void obtenerResultadosDevuelveUnaEntradaPorCadaEquipoDelDeporte() {
        Equipo equipoA = equipo(1L);
        Equipo equipoB = equipo(2L);

        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        partido.setRival("Rival CF");
        partido.setResultado("2-1");
        partido.setTipo("COPA");

        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipoA, equipoB));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partido);
        when(partidoDao.obtenerMasRelevantePorEquipo(2L)).thenReturn(null);

        List<ResultadoDTO> resultados = service.obtenerResultados("F");

        assertThat(resultados).hasSize(2);

        assertThat(resultados.get(0).getEquipo()).isEqualTo("Senior A");
        assertThat(resultados.get(0).getCategoria()).isEqualTo("SENIOR");
        // El id del partido permite abrir su ficha pública; el equipo sin partido no lo lleva.
        assertThat(resultados.get(0).getId()).isEqualTo(1L);
        assertThat(resultados.get(1).getId()).isNull();
        assertThat(resultados.get(0).getRival()).isEqualTo("Rival CF");
        assertThat(resultados.get(0).getTipo()).isEqualTo("COPA");
    }

    @Test
    void obtenerResultadosAgrupaPorCategoriaYOrdenaPorFechaDescendenteDentroDeCadaCategoria() {
        Equipo equipoSeniorA = equipoConCategoria(1L, "Senior");
        Equipo equipoSeniorB = equipoConCategoria(2L, "Senior");
        Equipo equipoJuvenil = equipoConCategoria(3L, "Juvenil");

        /*
         * Deliberadamente en un orden distinto al esperado, para probar
         * que el service reordena por categoría y fecha en vez de
         * limitarse a devolver el orden que trae equipoDao.
         */
        when(equipoDao.obtenerActivosPublicosPorDeporte("F"))
                .thenReturn(List.of(equipoJuvenil, equipoSeniorB, equipoSeniorA));
        /*
         * equipoDao.obtenerCategorias() devuelve el orden ASCENDENTE de
         * EQUIPO.orden ("Juvenil" antes que "Senior"); el service lo
         * invierte para que la categoría más "alta" (Senior) salga
         * primero en el listado de partidos.
         */
        when(equipoDao.obtenerCategorias()).thenReturn(List.of("Juvenil", "Senior"));

        Partido partidoSeniorA = new Partido();
        partidoSeniorA.setRival("Rival Reciente");
        partidoSeniorA.setDia(java.sql.Date.valueOf("2026-05-01"));

        Partido partidoSeniorB = new Partido();
        partidoSeniorB.setRival("Rival Antiguo");
        partidoSeniorB.setDia(java.sql.Date.valueOf("2026-01-01"));

        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoSeniorA);
        when(partidoDao.obtenerMasRelevantePorEquipo(2L)).thenReturn(partidoSeniorB);
        when(partidoDao.obtenerMasRelevantePorEquipo(3L)).thenReturn(null);

        List<ResultadoDTO> resultados = service.obtenerResultados("F");

        assertThat(resultados).hasSize(3);

        assertThat(resultados.get(0).getCategoria()).isEqualTo("Senior");
        assertThat(resultados.get(0).getRival()).isEqualTo("Rival Reciente");

        assertThat(resultados.get(1).getCategoria()).isEqualTo("Senior");
        assertThat(resultados.get(1).getRival()).isEqualTo("Rival Antiguo");

        assertThat(resultados.get(2).getCategoria()).isEqualTo("Juvenil");
        assertThat(resultados.get(2).getRival()).isNull();
    }

    @Test
    void obtenerResultadosPonePartidosSinFechaAlFinalDeSuCategoria() {
        Equipo equipoConFecha = equipoConCategoria(1L, "Senior");
        Equipo equipoSinFecha = equipoConCategoria(2L, "Senior");

        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipoSinFecha, equipoConFecha));
        when(equipoDao.obtenerCategorias()).thenReturn(List.of("Senior"));

        Partido partidoConFecha = new Partido();
        partidoConFecha.setDia(java.sql.Date.valueOf("2026-05-01"));

        Partido partidoSinFecha = new Partido();
        partidoSinFecha.setDia(null);

        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoConFecha);
        when(partidoDao.obtenerMasRelevantePorEquipo(2L)).thenReturn(partidoSinFecha);

        List<ResultadoDTO> resultados = service.obtenerResultados("F");

        assertThat(resultados).hasSize(2);
        assertThat(resultados.get(0).getDia()).isNotNull();
        assertThat(resultados.get(1).getDia()).isNull();
    }

    @Test
    void obtenerResultadosIncluyePlaceholderConRivalNuloParaEquiposSinPartidos() {
        Equipo equipoSinPartidos = equipo(2L);

        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipoSinPartidos));
        when(partidoDao.obtenerMasRelevantePorEquipo(2L)).thenReturn(null);

        List<ResultadoDTO> resultados = service.obtenerResultados("F");

        assertThat(resultados).hasSize(1);
        ResultadoDTO placeholder = resultados.get(0);

        assertThat(placeholder.getEquipo()).isEqualTo("Senior A");
        assertThat(placeholder.getCategoria()).isEqualTo("SENIOR");
        assertThat(placeholder.getRival()).isNull();
        assertThat(placeholder.getResultado()).isNull();
        assertThat(placeholder.getTipo()).isNull();
        assertThat(placeholder.getDia()).isNull();
        assertThat(placeholder.getDiaFormateado()).isNull();
        assertThat(placeholder.getHora()).isNull();
        assertThat(placeholder.getCampo()).isNull();
    }

    @Test
    void obtenerResultadosDevuelveListaVaciaSiNoHayEquiposDeEseDeporte() {
        when(equipoDao.obtenerActivosPublicosPorDeporte("FS")).thenReturn(List.of());

        assertThat(service.obtenerResultados("FS")).isEmpty();
    }

    @Test
    void obtenerResultadoPrimerEquipoDevuelveRivalVacioSiNoHayPartido() {
        // La app pinta la tarjeta "SIN PARTIDO PRIMER EQUIPO" (misma forma
        // que una jornada de descanso) en vez de un mensaje de texto, así
        // que aquí no se puede devolver null: siempre hay un ResultadoDTO.
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(null);

        ResultadoDTO resultado = service.obtenerResultadoPrimerEquipo();

        assertThat(resultado).isNotNull();
        assertThat(resultado.getEquipo()).isEqualTo("Primer Equipo");
        assertThat(resultado.getCategoria()).isEqualTo("Primer Equipo");
        assertThat(resultado.getRival()).isNull();
        assertThat(resultado.getResultado()).isNull();
    }

    @Test
    void obtenerResultadoPrimerEquipoUsaElCriterioLiteralDeEquipoYCategoria() {
        Partido partido = new Partido();
        partido.setRival("Rival CF");
        partido.setResultado("1-0");

        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(partido);

        ResultadoDTO resultado = service.obtenerResultadoPrimerEquipo();

        assertThat(resultado.getEquipo()).isEqualTo("Primer Equipo");
        assertThat(resultado.getCategoria()).isEqualTo("Primer Equipo");
        assertThat(resultado.getRival()).isEqualTo("Rival CF");
    }

    @Test
    void obtenerResultadoPrimerEquipoDejaDiaFormateadoVacioCuandoNoHayFecha() {
        Partido partido = new Partido();
        partido.setDia(null);

        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(partido);

        ResultadoDTO resultado = service.obtenerResultadoPrimerEquipo();

        assertThat(resultado.getDiaFormateado()).isEmpty();
        assertThat(resultado.getDia()).isNull();
    }

    // ---- descansa (importador FFCV) -------------------------------------------

    private static Partido partidoPendiente(long equipoId, LocalDate dia) {
        Partido partido = new Partido();
        partido.setId(equipoId * 10);
        partido.setEquipoId(equipoId);
        partido.setRival("Rival");
        partido.setDia(java.sql.Date.valueOf(dia));
        return partido;
    }

    @Test
    void obtenerResultadosMarcaDescansaSiElEquipoTieneDescansoYNingunPartidoEseFinDeSemana() {
        LocalDate sabado = LocalDate.now().plusDays(3);
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(null);
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isTrue());
    }

    @Test
    void obtenerResultadosNoMarcaDescansaSiElEquipoTienePartidoPendienteEseFinDeSemana() {
        LocalDate sabado = LocalDate.now().plusDays(3);
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoPendiente(1L, sabado.plusDays(1)));
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isFalse());
    }

    @Test
    void unEquipoQueDescansaElSabadoNoTieneProximoPartidoPendienteHastaElLunes() {
        LocalDate sabado = LocalDate.now().with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SATURDAY));

        for (int dias : new int[] { 1, 2 }) { // domingo y lunes: dentro del fin de semana, no descansa
            when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
            when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoPendiente(1L, sabado.plusDays(dias)));
            when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                    .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));

            assertThat(service.obtenerResultados("F")).as("+%d días", dias).singleElement()
                    .satisfies(r -> assertThat(r.isDescansa()).isFalse());
        }

        // El martes ya es otro fin de semana: el descanso sigue en pie.
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoPendiente(1L, sabado.plusDays(3)));

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isTrue());
    }

    @Test
    void obtenerResultadosNoMarcaDescansaSiElPartidoPendienteEsAnteriorAlDescanso() {
        LocalDate sabado = LocalDate.now().plusDays(8);
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partidoPendiente(1L, LocalDate.now().plusDays(2)));
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isFalse());
    }

    @Test
    void obtenerResultadosLlevaElIdDelPartidoPeroNoEnUnDescansoNiSinPartido() {
        LocalDate sabado = LocalDate.now().plusDays(3);

        Partido jugado = new Partido();
        jugado.setId(77L);
        jugado.setEquipoId(1L);
        jugado.setRival("Rival CF");
        jugado.setResultado("1-0");
        jugado.setDia(java.sql.Date.valueOf(LocalDate.now().minusDays(4)));

        when(equipoDao.obtenerActivosPublicosPorDeporte("F"))
                .thenReturn(List.of(equipo(1L), equipo(2L), equipo(3L)));
        // Equipo 1: partido jugado y descanso el fin de semana que viene -> descansa, sin id.
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(jugado);
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));
        // Equipo 2: partido real, sin descanso -> con id. Equipo 3: sin partido -> sin id.
        Partido proximo = partidoPendiente(2L, LocalDate.now().plusDays(2));
        proximo.setId(88L);
        when(partidoDao.obtenerMasRelevantePorEquipo(2L)).thenReturn(proximo);
        when(partidoDao.obtenerMasRelevantePorEquipo(3L)).thenReturn(null);
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(2L), any())).thenReturn(List.of());
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(3L), any())).thenReturn(List.of());

        List<ResultadoDTO> resultados = service.obtenerResultados("F");

        assertThat(resultados).hasSize(3);
        assertThat(resultados).filteredOn(r -> r.getEquipoId() == 1L).singleElement()
                .satisfies(r -> {
                    assertThat(r.isDescansa()).isTrue();
                    assertThat(r.getId()).isNull();
                });
        assertThat(resultados).filteredOn(r -> r.getEquipoId() == 2L).singleElement()
                .satisfies(r -> assertThat(r.getId()).isEqualTo(88L));
        assertThat(resultados).filteredOn(r -> r.getEquipoId() == 3L).singleElement()
                .satisfies(r -> assertThat(r.getId()).isNull());
    }

    @Test
    void obtenerResultadoPrimerEquipoLlevaElIdDelPartidoYNuloSiNoHayPartido() {
        Partido partido = new Partido();
        partido.setId(30L);
        partido.setRival("Rival CF");
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(partido);

        assertThat(service.obtenerResultadoPrimerEquipo().getId()).isEqualTo(30L);

        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(null);

        assertThat(service.obtenerResultadoPrimerEquipo().getId()).isNull();
    }

    // ---- resultado pendiente (reloj fijo: miércoles 21/10/2026 10:00, Madrid) ----

    private static final java.time.Clock MIERCOLES = java.time.Clock.fixed(
            java.time.LocalDateTime.of(2026, 10, 21, 10, 0).atZone(java.time.ZoneId.of("Europe/Madrid")).toInstant(),
            java.time.ZoneId.of("Europe/Madrid"));

    private PartidoServiceImpl serviceConReloj(java.time.Clock reloj) {
        return new PartidoServiceImpl(
                partidoDao, equipoGestionDao, equipoDao, convocatoriaDao, convocatoriaJugadorDao,
                descansoEquipoDao, justificacionFaltaPartidoDao, temporadaDao,
                invitadosService, eventoDao, convocatoriaService, AvisosTest.TEXTOS, reloj);
    }

    // ---- ausencia justificada en el calendario del jugador (reloj fijo: miércoles 21/10/2026 10:00) ----

    private Partido partidoDelSabado(boolean cancelado) {
        Partido partido = new Partido();
        partido.setId(1L);
        partido.setEquipoId(1L);
        partido.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 10, 24)));
        partido.setHora("11:00");
        partido.setCancelado(cancelado);
        return partido;
    }

    private List<PartidoDTO> calendarioDelJugador(Partido partido) {
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));

        return serviceConReloj(MIERCOLES).obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);
    }

    @Test
    void sinConvocatoriaIndicaSiElPartidoPedidoYaTieneConvocatoria() {
        Partido libre = partidoDelSabado(false);
        Partido convocado = partidoDelSabado(true);
        convocado.setId(2L);

        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(7L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPartidosSinConvocatoria(1L, 2L)).thenReturn(List.of(libre, convocado));
        when(convocatoriaDao.existePorPartido(1L, null)).thenReturn(false);
        when(convocatoriaDao.existePorPartido(2L, null)).thenReturn(true);

        List<PartidoDTO> resultado = serviceConReloj(MIERCOLES).obtenerPartidosSinConvocatoria(7L, 1L, 2L);

        assertThat(resultado).extracting(PartidoDTO::getTieneConvocatoria).containsExactly(false, true);
        // También viaja si está cancelado, para que la app no lo preseleccione.
        assertThat(resultado.get(1).isCancelado()).isTrue();
    }

    @Test
    void elCalendarioDelJugadorIncluyeSuAusenciaJustificadaYELPlazo() {
        com.mikedev.mutxamelcf.model.JustificacionFaltaPartido justificacion =
                new com.mikedev.mutxamelcf.model.JustificacionFaltaPartido();
        justificacion.setMotivo("Examen");
        justificacion.setPartidoId(1L);
        when(justificacionFaltaPartidoDao.obtenerPorJugadorYRango(
                40L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31))).thenReturn(List.of(justificacion));

        com.mikedev.mutxamelcf.model.Convocatoria convocatoria = new com.mikedev.mutxamelcf.model.Convocatoria();
        convocatoria.setId(200L);
        convocatoria.setHoraConvocatoria("9:30");
        when(convocatoriaDao.obtenerPorPartidoId(1L)).thenReturn(convocatoria);

        PartidoDTO partido = calendarioDelJugador(partidoDelSabado(false)).get(0);

        assertThat(partido.isAusenciaJustificada()).isTrue();
        assertThat(partido.getMotivoAusencia()).isEqualTo("Examen");
        assertThat(partido.isPuedeJustificar()).isTrue();
        // El plazo es la hora de convocatoria del día del partido, no la del partido.
        assertThat(partido.getLimiteJustificacion()).isEqualTo(java.time.LocalDateTime.of(2026, 10, 24, 9, 30));
    }

    @Test
    void elCalendarioDelJugadorNoRepiteConsultasPorPartido() {
        Partido uno = partidoDelSabado(false);
        Partido dos = partidoDelSabado(false);
        dos.setId(2L);

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(uno, dos));

        com.mikedev.mutxamelcf.model.JustificacionFaltaPartido deDos =
                new com.mikedev.mutxamelcf.model.JustificacionFaltaPartido();
        deDos.setPartidoId(2L);
        deDos.setMotivo("Viaje");
        when(justificacionFaltaPartidoDao.obtenerPorJugadorYRango(40L, desde, hasta)).thenReturn(List.of(deDos));

        List<PartidoDTO> resultado = serviceConReloj(MIERCOLES).obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);

        assertThat(resultado).extracting(PartidoDTO::isAusenciaJustificada).containsExactly(false, true);
        assertThat(resultado.get(1).getMotivoAusencia()).isEqualTo("Viaje");

        // Una sola consulta de justificaciones, y el Partido y la Convocatoria ya cargados se reutilizan.
        verify(justificacionFaltaPartidoDao, times(1)).obtenerPorJugadorYRango(40L, desde, hasta);
        verify(justificacionFaltaPartidoDao, never()).obtenerPorPartidoYJugador(any(), any());
        verify(partidoDao, never()).obtenerPorId(any());
        verify(convocatoriaDao, times(1)).obtenerPorPartidoId(1L);
        verify(convocatoriaDao, times(1)).obtenerPorPartidoId(2L);
    }

    @Test
    void sinConvocatoriaElPlazoEsLaHoraDelPartidoYSePuedeJustificarDesdeElMiercoles() {
        PartidoDTO partido = calendarioDelJugador(partidoDelSabado(false)).get(0);

        assertThat(partido.isAusenciaJustificada()).isFalse();
        assertThat(partido.getMotivoAusencia()).isNull();
        assertThat(partido.isPuedeJustificar()).isTrue();
        assertThat(partido.getLimiteJustificacion()).isEqualTo(java.time.LocalDateTime.of(2026, 10, 24, 11, 0));
    }

    @Test
    void fueraDePlazoOCanceladoNoSePuedeJustificar() {
        Partido ayer = partidoDelSabado(false);
        ayer.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 10, 20)));

        assertThat(calendarioDelJugador(ayer).get(0).isPuedeJustificar()).isFalse();
        assertThat(calendarioDelJugador(ayer).get(0).getLimiteJustificacion())
                .isEqualTo(java.time.LocalDateTime.of(2026, 10, 20, 11, 0));

        assertThat(calendarioDelJugador(partidoDelSabado(true)).get(0).isPuedeJustificar()).isFalse();
    }

    @Test
    void sinJugadorLosCamposDeAusenciaNoSeRellenan() {
        Partido partido = partidoDelSabado(false);
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);
        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partido));

        PartidoDTO dto = service.obtenerPorEquipoYRangoFechas(1L, desde, hasta).get(0);

        assertThat(dto.isAusenciaJustificada()).isFalse();
        assertThat(dto.isPuedeJustificar()).isFalse();
        assertThat(dto.getLimiteJustificacion()).isNull();
    }

    private ResultadoDTO resultadoDe(Partido partido) {
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(partido);
        return serviceConReloj(MIERCOLES).obtenerResultados("F").get(0);
    }

    // ---------- escudo del rival ----------

    private static Partido contra(String rival, Long clubId, Long escudoVersion) {
        Partido partido = new Partido();
        partido.setId(5L);
        partido.setEquipoId(1L);
        partido.setRival(rival);
        partido.setClubRivalId(clubId);
        partido.setEscudoRivalVersion(escudoVersion);
        return partido;
    }

    @Test
    void elResultadoDelPrimerEquipoLlevaElEscudoDelRivalSoloSiLoTiene() {
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo"))
                .thenReturn(contra("Pego C.F.", 7L, 3L));

        ResultadoDTO con = service.obtenerResultadoPrimerEquipo();

        assertThat(con.getEscudoRivalUrl()).isEqualTo("/api/public/escudos-rivales/7?v=3");
        assertThat(con.isRivalEsPropio()).isFalse();

        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo"))
                .thenReturn(contra("Pego C.F.", 7L, null));

        assertThat(service.obtenerResultadoPrimerEquipo().getEscudoRivalUrl()).isNull();

        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo"))
                .thenReturn(contra("Pego C.F.", null, null));

        assertThat(service.obtenerResultadoPrimerEquipo().getEscudoRivalUrl()).isNull();
    }

    @Test
    void contraUnEquipoNuestroNoHayEscudoYElRivalEsPropio() {
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo"))
                .thenReturn(contra("Mutxamel C.F. 'B'", null, null));

        ResultadoDTO resultado = service.obtenerResultadoPrimerEquipo();

        assertThat(resultado.isRivalEsPropio()).isTrue();
        assertThat(resultado.getEscudoRivalUrl()).isNull();
    }

    @Test
    void laTarjetaDeResultadosDeCualquierEquipoLlevaElEscudoYSiElRivalEsPropio() {
        ResultadoDTO normal = resultadoDe(contra("Orba C.F.", 9L, 1L));
        ResultadoDTO propio = resultadoDe(contra("CF Mutxamel B", null, null));

        assertThat(normal.getEscudoRivalUrl()).isEqualTo("/api/public/escudos-rivales/9?v=1");
        assertThat(normal.isRivalEsPropio()).isFalse();
        assertThat(propio.getEscudoRivalUrl()).isNull();
        assertThat(propio.isRivalEsPropio()).isTrue();
    }

    @Test
    void losListadosDePartidosDeCualquierEquipoLlevanElEscudoYSiElRivalEsPropio() {
        when(partidoDao.obtenerUltimosPorEquipo(1L, 5))
                .thenReturn(List.of(contra("Orba C.F.", 9L, 4L), contra("Mutxamel C.F. B", null, null)));

        List<PartidoDTO> partidos = service.obtenerUltimosPorEquipo(1L, 5);

        assertThat(partidos.get(0).getEscudoRivalUrl()).isEqualTo("/api/public/escudos-rivales/9?v=4");
        assertThat(partidos.get(0).isRivalEsPropio()).isFalse();
        assertThat(partidos.get(1).getEscudoRivalUrl()).isNull();
        assertThat(partidos.get(1).isRivalEsPropio()).isTrue();
    }

    private ClubRivalService conClubRivalService() {
        ClubRivalService clubes = org.mockito.Mockito.mock(ClubRivalService.class);
        service.setClubRivalService(clubes);
        return clubes;
    }

    @Test
    void crearEnlazaElPartidoConSuClubRivalYLaRespuestaLlevaSuEscudo() {
        ClubRivalService clubes = conClubRivalService();
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(equipoDao.obtenerEquipoPorId(1L)).thenReturn(equipo(1L));
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> {
            Partido partido = invocation.getArgument(0);
            partido.setId(5L);
            return partido;
        });
        when(partidoDao.obtenerPorId(5L)).thenReturn(contra("Rival CF", 7L, 2L));

        PartidoDTO dto = service.crear(1L, requestValido());

        verify(clubes).enlazarPartido(5L, "Rival CF");
        assertThat(dto.getEscudoRivalUrl()).isEqualTo("/api/public/escudos-rivales/7?v=2");
    }

    @Test
    void crearComoAdminEnlazaElPartidoConSuClubRival() {
        ClubRivalService clubes = conClubRivalService();
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> {
            Partido partido = invocation.getArgument(0);
            partido.setId(5L);
            return partido;
        });

        service.crearComoAdmin(requestValido());

        verify(clubes).enlazarPartido(5L, "Rival CF");
    }

    @Test
    void alCambiarElRivalDesdeLaAppOElPanelElPartidoSeVuelveAEnlazar() {
        ClubRivalService clubes = conClubRivalService();
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);
        existente.setRival("Otro CF");
        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(equipoDao.obtenerEquipoPorId(1L)).thenReturn(equipo(1L));

        service.actualizar(1L, 5L, requestValido());
        service.actualizarComoAdmin(5L, requestValido());

        // El rival ya es el nuevo cuando se enlaza.
        verify(clubes, times(2)).enlazarPartido(5L, "Rival CF");
    }

    @Test
    void sinElServicioDeClubesElPartidoSeGuardaIgual() {
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PartidoDTO dto = service.crearComoAdmin(requestValido());

        assertThat(dto.getEscudoRivalUrl()).isNull();
    }

    @Test
    void partidoDelSabadoPasadoSinResultadoSeMarcaPendiente() {
        ResultadoDTO dto = resultadoDe(partidoPendiente(1L, LocalDate.of(2026, 10, 17)));

        assertThat(dto.getRival()).isEqualTo("Rival");
        assertThat(dto.isPendienteResultado()).isTrue();
    }

    @Test
    void partidoDelSabadoPasadoConResultadoNoEstaPendiente() {
        Partido jugado = partidoPendiente(1L, LocalDate.of(2026, 10, 17));
        jugado.setResultado("2-1");

        ResultadoDTO dto = resultadoDe(jugado);

        assertThat(dto.getResultado()).isEqualTo("2-1");
        assertThat(dto.isPendienteResultado()).isFalse();
    }

    @Test
    void unPartidoConSoloGolesNoEstaPendiente() {
        Partido jugado = partidoPendiente(1L, LocalDate.of(2026, 10, 17));
        jugado.setGolesFavor(2);
        jugado.setGolesContra(1);

        assertThat(resultadoDe(jugado).isPendienteResultado()).isFalse();
    }

    @Test
    void unResultadoSoloConGuionesSigueEstandoPendiente() {
        Partido jugado = partidoPendiente(1L, LocalDate.of(2026, 10, 17));
        jugado.setResultado(" - ");

        assertThat(resultadoDe(jugado).isPendienteResultado()).isTrue();
    }

    @Test
    void unPartidoFuturoOCanceladoNoEstaPendiente() {
        assertThat(resultadoDe(partidoPendiente(1L, LocalDate.of(2026, 10, 24))).isPendienteResultado()).isFalse();

        Partido cancelado = partidoPendiente(1L, LocalDate.of(2026, 10, 17));
        cancelado.setCancelado(true);
        assertThat(resultadoDe(cancelado).isPendienteResultado()).isFalse();
    }

    @Test
    void unPartidoDeHoyEstaPendienteSoloCuandoLaHoraYaHaPasado() {
        Partido hoy = partidoPendiente(1L, LocalDate.of(2026, 10, 21));

        hoy.setHora("09:30");
        assertThat(resultadoDe(hoy).isPendienteResultado()).isTrue();

        hoy.setHora("18:00");
        assertThat(resultadoDe(hoy).isPendienteResultado()).isFalse();

        hoy.setHora(null);
        assertThat(resultadoDe(hoy).isPendienteResultado()).isFalse();
    }

    @Test
    void elPrimerEquipoTambienIndicaQueEstaPendiente() {
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo"))
                .thenReturn(partidoPendiente(1L, LocalDate.of(2026, 10, 17)));

        ResultadoDTO dto = serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo();

        assertThat(dto.isPendienteResultado()).isTrue();
    }

    @Test
    void unPartidoPasadoPendienteNoAnulaElDescansoDelFinDeSemanaSiguiente() {
        LocalDate sabadoSiguiente = LocalDate.of(2026, 10, 24);
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabadoSiguiente, null)));

        ResultadoDTO dto = resultadoDe(partidoPendiente(1L, LocalDate.of(2026, 10, 17)));

        assertThat(dto.isDescansa()).isTrue();
        assertThat(dto.isPendienteResultado()).isTrue();
    }

    @Test
    void obtenerResultadosMarcaDescansaSiElUnicoPartidoYaTieneResultado() {
        LocalDate sabado = LocalDate.now().plusDays(3);
        Partido jugado = partidoPendiente(1L, LocalDate.now().minusDays(4));
        jugado.setResultado("2-1");
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(jugado);
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(1L, 1L, sabado, null)));

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isTrue());
    }

    @Test
    void obtenerResultadosNoMarcaDescansaSinDescansoRegistrado() {
        when(equipoDao.obtenerActivosPublicosPorDeporte("F")).thenReturn(List.of(equipo(1L)));
        when(partidoDao.obtenerMasRelevantePorEquipo(1L)).thenReturn(null);

        assertThat(service.obtenerResultados("F")).singleElement()
                .satisfies(r -> assertThat(r.isDescansa()).isFalse());
    }

    @Test
    void obtenerResultadoPrimerEquipoMarcaDescansaSiNoHayPartidoPeroSiDescanso() {
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(null);
        when(equipoDao.obtenerEquipoPorNombre("Primer Equipo")).thenReturn(equipo(21L));
        when(descansoEquipoDao.obtenerDesde(org.mockito.ArgumentMatchers.eq(21L), any()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.DescansoEquipo(
                        1L, 21L, LocalDate.now().plusDays(3), null)));

        assertThat(service.obtenerResultadoPrimerEquipo().isDescansa()).isTrue();
    }


    // ---------- listados y validación por temporada activa ----------

    private static com.mikedev.mutxamelcf.model.Temporada temporadaActiva() {
        com.mikedev.mutxamelcf.model.Temporada t = new com.mikedev.mutxamelcf.model.Temporada();
        t.setId(2L);
        t.setActiva(1);
        t.setFechaInicio(java.sql.Date.valueOf("2026-07-01"));
        t.setFechaFin(java.sql.Date.valueOf("2027-06-30"));
        return t;
    }

    private static Partido partidoDelDia(String dia, String resultado) {
        Partido p = new Partido();
        p.setDia(java.sql.Date.valueOf(dia));
        p.setResultado(resultado);
        return p;
    }

    @Test
    void unPartidoSinResultadoDeLaTemporadaAnteriorNoImpideCrearElPrimeroDeLaActiva() {
        when(temporadaDao.obtenerTemporadaActiva()).thenReturn(temporadaActiva());
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(partidoDelDia("2026-06-14", null)));
        when(partidoDao.crear(any(Partido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.crear(1L, requestValido())).isNotNull();
    }

    @Test
    void unPartidoSinResultadoDeLaTemporadaActivaSiImpideCrearOtro() {
        when(temporadaDao.obtenerTemporadaActiva()).thenReturn(temporadaActiva());
        when(equipoGestionDao.existeEquipo(1L)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(
                partidoDelDia("2026-10-17", null), partidoDelDia("2026-06-14", "1-0")));

        assertThatThrownBy(() -> service.crear(1L, requestValido())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tenga el resultado puesto");
    }

    @Test
    void obtenerPorEquipoSoloDevuelveLosPartidosDeLaTemporadaActivaEnElMismoOrden() {
        when(temporadaDao.obtenerTemporadaActiva()).thenReturn(temporadaActiva());
        Partido reciente = partidoDelDia("2026-10-17", "2-0");
        Partido sinFecha = new Partido();
        Partido anterior = partidoDelDia("2026-06-14", "1-0");
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(reciente, anterior, sinFecha));

        List<PartidoDTO> resultado = service.obtenerPorEquipo(1L);

        // El de la temporada anterior sale; el que no tiene fecha se conserva.
        assertThat(resultado).hasSize(2);
        assertThat(resultado.get(0).getResultado()).isEqualTo("2-0");
    }

    @Test
    void obtenerPorEquipoSinTemporadaActivaNoFiltraNada() {
        when(temporadaDao.obtenerTemporadaActiva()).thenReturn(null);
        when(partidoDao.obtenerPorEquipo(1L)).thenReturn(List.of(
                partidoDelDia("2026-10-17", "2-0"), partidoDelDia("2025-06-14", "1-0")));

        assertThat(service.obtenerPorEquipo(1L)).hasSize(2);
    }

    // ---- jugadores de otros equipos invitados (docs/convocatoria-invitados.md) --------------------

    @Test
    void elCalendarioDelJugadorIncluyeLosPartidosDeOtrosEquiposEnLosQueEsInvitadoAutorizado() {
        Partido propio = partidoDelSabado(false);

        Partido deOtroEquipo = new Partido();
        deOtroEquipo.setId(9L);
        deOtroEquipo.setEquipoId(5L);
        deOtroEquipo.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 10, 17)));
        deOtroEquipo.setHora("10:00");

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(propio));
        when(invitadosService.partidosComoInvitado(40L, desde, hasta)).thenReturn(List.of(deOtroEquipo));
        when(convocatoriaDao.obtenerPorPartidoId(9L)).thenReturn(convocatoriaDePartido(300L));
        when(convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(300L, 40L))
                .thenReturn(new com.mikedev.mutxamelcf.model.ConvocatoriaJugador(1L, 300L, 40L));

        List<PartidoDTO> calendario = serviceConReloj(MIERCOLES).obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L);

        // Ordenados por fecha: primero el del otro equipo (17/10), luego el propio (24/10).
        assertThat(calendario).extracting(PartidoDTO::getId).containsExactly(9L, 1L);
        assertThat(calendario.get(0).isInvitado()).isTrue();
        assertThat(calendario.get(0).getConvocado()).isTrue();
        assertThat(calendario.get(1).isInvitado()).isFalse();
    }

    @Test
    void elCalendarioDelJugadorDeUnInvitadoTambienLlevaSuAusenciaJustificada() {
        Partido deOtroEquipo = new Partido();
        deOtroEquipo.setId(9L);
        deOtroEquipo.setEquipoId(5L);
        deOtroEquipo.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 10, 24)));
        deOtroEquipo.setHora("10:00");

        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        com.mikedev.mutxamelcf.model.JustificacionFaltaPartido justificacion =
                new com.mikedev.mutxamelcf.model.JustificacionFaltaPartido();
        justificacion.setPartidoId(9L);
        justificacion.setMotivo("Examen");

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of());
        when(invitadosService.partidosComoInvitado(40L, desde, hasta)).thenReturn(List.of(deOtroEquipo));
        when(justificacionFaltaPartidoDao.obtenerPorJugadorYRango(40L, desde, hasta)).thenReturn(List.of(justificacion));
        when(convocatoriaDao.obtenerPorPartidoId(9L)).thenReturn(convocatoriaDePartido(300L));

        PartidoDTO partido = serviceConReloj(MIERCOLES).obtenerPorEquipoYRangoFechas(1L, desde, hasta, 40L).get(0);

        assertThat(partido.isInvitado()).isTrue();
        assertThat(partido.isAusenciaJustificada()).isTrue();
        assertThat(partido.getMotivoAusencia()).isEqualTo("Examen");
    }

    @Test
    void sinJugadorNoSeBuscanPartidosComoInvitado() {
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);

        when(partidoDao.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of(partidoDelSabado(false)));

        List<PartidoDTO> calendario = serviceConReloj(MIERCOLES).obtenerPorEquipoYRangoFechas(1L, desde, hasta);

        assertThat(calendario).hasSize(1);
        verify(invitadosService, never()).partidosComoInvitado(any(), any(), any());
    }

    private com.mikedev.mutxamelcf.model.Convocatoria convocatoriaDePartido(Long id) {
        com.mikedev.mutxamelcf.model.Convocatoria convocatoria = new com.mikedev.mutxamelcf.model.Convocatoria();
        convocatoria.setId(id);
        return convocatoria;
    }

    @Test
    void cancelarUnPartidoAvisaAlServicioDeInvitadosAntesDeCancelarlo() {
        Partido partido = partidoDelSabado(false);

        when(partidoDao.obtenerPorId(1L)).thenReturn(partido);
        when(equipoGestionDao.puedeGestionarEquipo(7L, 1L)).thenReturn(true);

        serviceConReloj(MIERCOLES).cancelar(7L, 1L);

        var orden = org.mockito.Mockito.inOrder(invitadosService, partidoDao);
        orden.verify(invitadosService).alCancelarPartido(partido);
        orden.verify(partidoDao).cancelar(1L);
    }

    @Test
    void eliminarUnPartidoAvisaAlServicioDeInvitadosAntesDeBorrarlo() {
        Partido partido = partidoDelSabado(false);

        when(partidoDao.obtenerPorId(1L)).thenReturn(partido);
        when(equipoGestionDao.puedeGestionarEquipo(7L, 1L)).thenReturn(true);

        serviceConReloj(MIERCOLES).eliminar(7L, 1L);
        serviceConReloj(MIERCOLES).eliminarComoAdmin(1L);

        var orden = org.mockito.Mockito.inOrder(invitadosService, partidoDao);
        orden.verify(invitadosService).alCancelarPartido(partido);
        orden.verify(partidoDao).eliminar(1L);
        orden.verify(invitadosService).alCancelarPartido(partido);
        orden.verify(partidoDao).eliminar(1L);
    }

    @Test
    void siNoSePuedeCancelarNoSeAvisaALosInvitados() {
        Partido partido = partidoDelSabado(false);

        when(partidoDao.obtenerPorId(1L)).thenReturn(partido);
        when(equipoGestionDao.puedeGestionarEquipo(7L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> serviceConReloj(MIERCOLES).cancelar(7L, 1L)).isInstanceOf(SecurityException.class);

        verify(invitadosService, never()).alCancelarPartido(any());
    }

    // ---- cambio de fecha y jugadores invitados (docs/convocatoria-invitados.md) -----------------

    @Test
    void actualizarConOtraFechaAvisaAlServicioDeInvitadosConLaFechaAntiguaYLaNueva() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);
        existente.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 2, 21)));

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(true);
        when(equipoDao.obtenerEquipoPorId(1L)).thenReturn(equipo(1L));

        service.actualizar(1L, 5L, requestValido());

        // requestValido() es el 1/3/2026: el servicio ya ve el partido con su fecha nueva.
        var orden = org.mockito.Mockito.inOrder(partidoDao, invitadosService);
        orden.verify(partidoDao).actualizar(existente);
        orden.verify(invitadosService).alCambiarFechaPartido(
                existente, LocalDate.of(2026, 2, 21), LocalDate.of(2026, 3, 1));
    }

    @Test
    void actualizarComoAdminConOtraFechaTambienAvisaAlServicioDeInvitados() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);
        existente.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 2, 21)));

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);

        service.actualizarComoAdmin(5L, requestValido());

        verify(invitadosService).alCambiarFechaPartido(
                existente, LocalDate.of(2026, 2, 21), LocalDate.of(2026, 3, 1));
    }

    @Test
    void siFallaLaActualizacionNoSeAvisaALosInvitados() {
        Partido existente = new Partido();
        existente.setId(5L);
        existente.setEquipoId(1L);
        existente.setDia(java.sql.Date.valueOf(LocalDate.of(2026, 2, 21)));

        when(partidoDao.obtenerPorId(5L)).thenReturn(existente);
        when(equipoGestionDao.puedeGestionarEquipo(1L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.actualizar(1L, 5L, requestValido())).isInstanceOf(SecurityException.class);

        verify(invitadosService, never()).alCambiarFechaPartido(any(), any(), any());
    }

    // ---- portada del Primer Equipo en directo (reloj fijo: miércoles 21/10/2026 10:00) ----

    private static final LocalDate DIA_DEL_MIERCOLES = LocalDate.of(2026, 10, 21);

    private Partido partidoDePortada(Long id, LocalDate dia) {
        Partido partido = new Partido();
        partido.setId(id);
        partido.setEquipoId(21L);
        partido.setRival("Pego C.F.");
        partido.setDia(java.sql.Date.valueOf(dia));
        partido.setHora("09:00");
        when(partidoDao.obtenerMasRelevantePorEquipoNombre("Primer Equipo", "Primer Equipo")).thenReturn(partido);
        return partido;
    }

    private static com.mikedev.mutxamelcf.model.EventoDirectoResumen evento(String tipo) {
        return new com.mikedev.mutxamelcf.model.EventoDirectoResumen(tipo, null, null);
    }

    private static com.mikedev.mutxamelcf.model.EventoDirectoResumen gol(String nombre, String apellidos,
            String nombreRetransmision, long id) {
        return new com.mikedev.mutxamelcf.model.EventoDirectoResumen("GOL_FAVOR", null,
                new com.mikedev.mutxamelcf.model.JugadorBasico(id, null, nombre, apellidos, nombreRetransmision));
    }

    private static com.mikedev.mutxamelcf.model.EventoDirectoResumen golDeTexto(String texto) {
        return new com.mikedev.mutxamelcf.model.EventoDirectoResumen("GOL_FAVOR", texto, null);
    }

    private ResultadoDTO portadaConEventos(Partido partido,
            com.mikedev.mutxamelcf.model.EventoDirectoResumen... eventos) {
        when(eventoDao.obtenerResumenNoAnulados(partido.getId())).thenReturn(List.of(eventos));
        return serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo("es");
    }

    @Test
    void laPortadaAntesDeEmpezarNoEstaEnJuegoNiTraeFaseNiMarcador() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);

        ResultadoDTO dto = portadaConEventos(partido);

        assertThat(dto.isEnJuego()).isFalse();
        assertThat(dto.getFase()).isNull();
        assertThat(dto.getGolesFavor()).isNull();
        assertThat(dto.getGolesContra()).isNull();
        assertThat(dto.getGoleadores()).isEmpty();
        assertThat(dto.getResultado()).isNull();
    }

    @Test
    void laPortadaEnLaPrimeraParteEstaEnJuegoConElMarcadorYElResultadoVacio() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);

        ResultadoDTO dto = portadaConEventos(partido, evento("INICIO"), gol("Pablo", "Garcia", "Pablito", 10),
                evento("GOL_CONTRA"), gol("Pablo", "Garcia", "Pablito", 10));

        assertThat(dto.isEnJuego()).isTrue();
        assertThat(dto.getFase()).isEqualTo("PRIMERA_PARTE");
        assertThat(dto.getGolesFavor()).isEqualTo(2);
        assertThat(dto.getGolesContra()).isEqualTo(1);
        // Hasta el final no hay resultado, y en juego no es un "pendiente de resultado".
        assertThat(dto.getResultado()).isNull();
        assertThat(dto.isPendienteResultado()).isFalse();
        // Los goleadores solo salen con el partido finalizado.
        assertThat(dto.getGoleadores()).isEmpty();
    }

    @Test
    void laPortadaEnElDescansoYLaSegundaParteSiguenEnJuego() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);

        ResultadoDTO descanso = portadaConEventos(partido, evento("INICIO"), evento("GOL_CONTRA"),
                evento("DESCANSO"));
        assertThat(descanso.isEnJuego()).isTrue();
        assertThat(descanso.getFase()).isEqualTo("DESCANSO");
        assertThat(descanso.getGolesContra()).isEqualTo(1);

        ResultadoDTO segunda = portadaConEventos(partido, evento("INICIO"), evento("DESCANSO"),
                evento("SEGUNDA_PARTE"), golDeTexto("Otro"));
        assertThat(segunda.isEnJuego()).isTrue();
        assertThat(segunda.getFase()).isEqualTo("SEGUNDA_PARTE");
        assertThat(segunda.getGolesFavor()).isEqualTo(1);
    }

    @Test
    void laPortadaFinalizadaTraeLosGoleadoresAgrupadosConSuNombreDeRetransmision() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);
        partido.setResultado("4-1");

        ResultadoDTO dto = portadaConEventos(partido, evento("INICIO"),
                gol("Pablo", "Garcia", "Pepe", 10),
                gol("Luis", "Lopez", null, 11),
                evento("GOL_CONTRA"),
                gol("Pablo", "Garcia", "Pepe", 10),
                golDeTexto("p.p."),
                golDeTexto("Rubén G."),
                new com.mikedev.mutxamelcf.model.EventoDirectoResumen("GOL_FAVOR", null, null),
                evento("FINAL"));

        assertThat(dto.isEnJuego()).isFalse();
        assertThat(dto.getFase()).isEqualTo("FINALIZADO");
        assertThat(dto.getGolesFavor()).isEqualTo(6);
        assertThat(dto.getGolesContra()).isEqualTo(1);
        assertThat(dto.getResultado()).isEqualTo("4-1");
        // En orden de aparición, "Pepe (2)" agrupado, sin el gol sin autor.
        assertThat(dto.getGoleadores()).containsExactly(
                "Pepe (2)", "Luis Lopez", "Gol en propia puerta del rival", "Rubén G.");
    }

    @Test
    void laPortadaFinalizadaUsaElIdiomaDeLaAppSoloParaLaPropiaPuerta() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);
        when(eventoDao.obtenerResumenNoAnulados(30L)).thenReturn(List.of(evento("INICIO"),
                golDeTexto("p.p."), golDeTexto("p.p."), evento("FINAL")));

        assertThat(serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo("ca").getGoleadores())
                .containsExactly("Gol en pròpia porta del rival (2)");
        assertThat(serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo("en").getGoleadores())
                .containsExactly("Own goal by the opponent (2)");
        assertThat(serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo().getGoleadores())
                .containsExactly("Gol en propia puerta del rival (2)");
        assertThat(partido).isNotNull();
    }

    @Test
    void deshacerElFinalOUnGolSeReflejaEnLaPortadaPorqueSoloCuentanLosEventosNoAnulados() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);

        // Con el final deshecho (anulado) el DAO ya no lo devuelve: vuelve a estar en juego.
        ResultadoDTO dto = portadaConEventos(partido, evento("INICIO"), gol("Pablo", "Garcia", "Pepe", 10));

        assertThat(dto.isEnJuego()).isTrue();
        assertThat(dto.getFase()).isEqualTo("PRIMERA_PARTE");
        assertThat(dto.getGoleadores()).isEmpty();
    }

    @Test
    void laPortadaHaceUnaSolaConsultaDeEventosYNoConsultaUnPartidoFuturo() {
        Partido partido = partidoDePortada(30L, DIA_DEL_MIERCOLES);
        when(eventoDao.obtenerResumenNoAnulados(30L)).thenReturn(List.of(
                evento("INICIO"), gol("Pablo", "Garcia", "Pepe", 10), gol("Luis", "Lopez", null, 11)));

        serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo("es");

        verify(eventoDao, times(1)).obtenerResumenNoAnulados(30L);
        org.mockito.Mockito.verifyNoMoreInteractions(eventoDao);

        org.mockito.Mockito.clearInvocations(eventoDao);
        partido.setDia(java.sql.Date.valueOf(DIA_DEL_MIERCOLES.plusDays(3)));

        ResultadoDTO futuro = serviceConReloj(MIERCOLES).obtenerResultadoPrimerEquipo("es");

        assertThat(futuro.getFase()).isNull();
        org.mockito.Mockito.verifyNoInteractions(eventoDao);
    }
}
