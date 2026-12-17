package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;

@ExtendWith(MockitoExtension.class)
class HorarioEntrenamientoServiceImplTest {

    @Mock
    private HorarioEntrenamientoDao horarioEntrenamientoDao;

    @Mock
    private EquipoGestionDao equipoGestionDao;

    @Mock
    private SesionEntrenamientoService sesionEntrenamientoService;

    @Mock
    private com.mikedev.mutxamelcf.dao.HorarioAvisoPendienteDao avisoPendienteDao;

    @Mock
    private com.mikedev.mutxamelcf.service.TemporadaService temporadaService;

    private HorarioEntrenamientoServiceImpl service;

    private static final Long USUARIO_ID = 1L;
    private static final Long EQUIPO_ID = 10L;
    private static final Long HORARIO_ID = 20L;

    /** Miércoles 21/10/2026, 12:00 en Madrid. */
    private static final java.time.Clock RELOJ = java.time.Clock.fixed(
            LocalDate.of(2026, 10, 21).atTime(12, 0).atZone(java.time.ZoneId.of("Europe/Madrid")).toInstant(),
            java.time.ZoneId.of("Europe/Madrid"));

    @BeforeEach
    void setUp() {
        service = new HorarioEntrenamientoServiceImpl(horarioEntrenamientoDao, equipoGestionDao,
                sesionEntrenamientoService, avisoPendienteDao, temporadaService, RELOJ);
        Mockito.lenient().when(sesionEntrenamientoService.retirarFuturasPorHorario(any(), any()))
                .thenReturn(com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo.NINGUNA);
    }

    private static HorarioEntrenamientoCrearRequest requestCrearValido() {
        HorarioEntrenamientoCrearRequest request = new HorarioEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setDiaSemana(2);
        request.setHora("18:00");
        request.setLugar("Campo Municipal");
        return request;
    }

    private static HorarioEntrenamiento horarioExistente(int diaSemana, boolean activo) {
        HorarioEntrenamiento horario = new HorarioEntrenamiento();
        horario.setId(HORARIO_ID);
        horario.setEquipoId(EQUIPO_ID);
        horario.setDiaSemana(diaSemana);
        horario.setHora("18:00");
        horario.setLugar("Campo Municipal");
        horario.setActivo(activo);
        return horario;
    }

    // ---------- crear ----------

    @Test
    void crearLanzaExcepcionSiElUsuarioNoEstaAutenticado() {
        assertThatThrownBy(() -> service.crear(null, requestCrearValido()))
                .isInstanceOf(SecurityException.class);

        Mockito.verifyNoInteractions(horarioEntrenamientoDao, sesionEntrenamientoService);
    }

    @Test
    void crearLanzaExcepcionSiElDiaSemanaEsInvalido() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoCrearRequest request = requestCrearValido();
        request.setDiaSemana(8);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("día de la semana");
    }

    @Test
    void crearLanzaExcepcionSiElEquipoNoExiste() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestCrearValido()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void crearLanzaExcepcionSiNoEsCoordinadorNiAdmin() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestCrearValido()))
                .isInstanceOf(SecurityException.class)
                .hasMessage(HorarioEntrenamientoServiceImpl.MENSAJE_SOLO_COORDINACION);

        verify(horarioEntrenamientoDao, never()).crear(any());
    }

    @Test
    void crearGuardaElHorarioYGeneraSesionesDeInmediato() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");

        when(horarioEntrenamientoDao.crear(any(HorarioEntrenamiento.class))).thenAnswer(invocation -> {
            HorarioEntrenamiento horario = invocation.getArgument(0);
            horario.setId(HORARIO_ID);
            return horario;
        });

        HorarioEntrenamientoResponse respuesta = service.crear(USUARIO_ID, requestCrearValido());

        assertThat(respuesta.getId()).isEqualTo(HORARIO_ID);
        assertThat(respuesta.getEquipo()).isEqualTo("Alevin A");
        assertThat(respuesta.isActivo()).isTrue();

        verify(sesionEntrenamientoService).generarSesiones(eq(HORARIO_ID), any(LocalDate.class));
    }

    // ---------- actualizar ----------

    @Test
    void actualizarLanzaExcepcionSiElHorarioNoExiste() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(null);

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(2);
        request.setHora("18:00");
        request.setActivo(true);

        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void actualizarLanzaExcepcionSiNoEsCoordinadorNiAdmin() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(false);

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(2);
        request.setHora("18:00");
        request.setActivo(true);

        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, request))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void actualizarCambiandoSoloHoraRegeneraSinCancelarFuturas() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(2);
        request.setHora("19:00");
        request.setLugar("Otro campo");
        request.setActivo(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        verify(sesionEntrenamientoService, never()).retirarFuturasPorHorario(anyLong(), any());
        verify(sesionEntrenamientoService).generarSesiones(eq(HORARIO_ID), any(LocalDate.class));
    }

    @Test
    void actualizarCambiandoElDiaCancelaFuturasYRegenera() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(4);
        request.setHora("18:00");
        request.setActivo(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        verify(sesionEntrenamientoService).retirarFuturasPorHorario(eq(HORARIO_ID), any());
        verify(sesionEntrenamientoService).generarSesiones(eq(HORARIO_ID), any(LocalDate.class));
    }

    @Test
    void actualizarDesactivandoCancelaFuturasYNoRegenera() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(2);
        request.setHora("18:00");
        request.setActivo(false);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        verify(sesionEntrenamientoService).retirarFuturasPorHorario(eq(HORARIO_ID), any());
        verify(sesionEntrenamientoService, never()).generarSesiones(anyLong(), any());
    }

    // ---------- eliminar ----------

    @Test
    void eliminarLanzaExcepcionSiNoEsCoordinadorNiAdmin() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.eliminar(USUARIO_ID, HORARIO_ID))
                .isInstanceOf(SecurityException.class);

        verify(horarioEntrenamientoDao, never()).actualizar(any());
    }

    @Test
    void eliminarDesactivaYCancelaSesionesFuturas() {
        HorarioEntrenamiento horario = horarioExistente(2, true);

        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.eliminar(USUARIO_ID, HORARIO_ID);

        assertThat(horario.isActivo()).isFalse();
        verify(horarioEntrenamientoDao).actualizar(horario);
        verify(sesionEntrenamientoService).retirarFuturasPorHorario(eq(HORARIO_ID), any());
    }

    // ---------- obtenerActivosPorEquipo ----------

    @Test
    void obtenerActivosPorEquipoLanzaExcepcionSinPermiso() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.obtenerActivosPorEquipo(USUARIO_ID, EQUIPO_ID))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void obtenerActivosPorEquipoDevuelveLosHorariosMapeados() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");
        when(horarioEntrenamientoDao.obtenerActivosPorEquipo(EQUIPO_ID))
                .thenReturn(List.of(horarioExistente(2, true)));

        List<HorarioEntrenamientoResponse> resultado = service.obtenerActivosPorEquipo(USUARIO_ID, EQUIPO_ID);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).getEquipo()).isEqualTo("Alevin A");
    }

    // ---------- horario semanal: solo coordinadores y ADMIN_APP ----------

    @Test
    void unEntrenadorDelEquipoPuedeConsultarElHorarioPeroNoCrearloEditarloNiBorrarlo() {
        // Entrenador: gestiona el equipo (consulta) pero no es coordinador ni admin
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(false);
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(horarioEntrenamientoDao.obtenerActivosPorEquipo(EQUIPO_ID))
                .thenReturn(List.of(horarioExistente(2, true)));

        assertThat(service.obtenerActivosPorEquipo(USUARIO_ID, EQUIPO_ID)).hasSize(1);
        assertThat(service.puedeGestionarHorario(USUARIO_ID)).isFalse();

        HorarioEntrenamientoActualizarRequest actualizar = new HorarioEntrenamientoActualizarRequest();
        actualizar.setDiaSemana(2);
        actualizar.setHora("18:00");
        actualizar.setActivo(true);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, requestCrearValido())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, actualizar))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.eliminar(USUARIO_ID, HORARIO_ID)).isInstanceOf(SecurityException.class);

        Mockito.verifyNoInteractions(sesionEntrenamientoService);
        verify(horarioEntrenamientoDao, never()).crear(any());
        verify(horarioEntrenamientoDao, never()).actualizar(any());
    }

    @Test
    void puedeGestionarHorarioDependeDeSerCoordinadorOAdminYNoDeSerEntrenador() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        assertThat(service.puedeGestionarHorario(USUARIO_ID)).isTrue();
        assertThat(service.puedeGestionarHorario(null)).isFalse();
        verify(equipoGestionDao, never()).puedeGestionarEquipo(anyLong(), anyLong());
    }
    // ---------- hora de fin ----------

    private HorarioEntrenamientoActualizarRequest actualizacion(String hora, String lugar) {
        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();
        request.setDiaSemana(2);
        request.setHora(hora);
        request.setLugar(lugar);
        request.setActivo(true);
        return request;
    }

    @Test
    void unPutSinHoraFinConservaLaQueTenia() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setHoraFin("19:30");
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        // La app 1.0.17 no envía horaFin: setHoraFin no se llama
        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "Campo Municipal"));

        assertThat(existente.getHoraFin()).isEqualTo("19:30");
    }

    @Test
    void unPutConHoraFinNulaExplicitaLaBorra() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setHoraFin("19:30");
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", "Campo Municipal");
        request.setHoraFin(null);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        assertThat(existente.getHoraFin()).isNull();
    }

    @Test
    void siLaHoraCambiaYLaFinConservadaYaNoVale_SeBorra() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setHoraFin("19:30");
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("20:00", "Campo Municipal"));

        assertThat(existente.getHoraFin()).isNull();
    }

    @Test
    void laHoraFinTieneQueSerPosteriorAlInicio() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoCrearRequest request = requestCrearValido();
        request.setHoraFin("17:30");

        assertThatThrownBy(() -> service.crear(USUARIO_ID, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("posterior");
    }

    @Test
    void elEntrenamientoNoPuedeDurarMasDeTresHoras() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoCrearRequest request = requestCrearValido();
        request.setHoraFin("21:30");

        assertThatThrownBy(() -> service.crear(USUARIO_ID, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("3 horas");
    }

    // ---------- franja del horario semanal (15:00–23:00) ----------

    private static final String MENSAJE_FRANJA = "Los entrenamientos del horario semanal son entre las 15:00 y las 23:00.";

    private HorarioEntrenamientoResponse crearEn(String hora, String horaFin) {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        Mockito.lenient().when(horarioEntrenamientoDao.crear(any(HorarioEntrenamiento.class))).thenAnswer(invocation -> {
            HorarioEntrenamiento horario = invocation.getArgument(0);
            horario.setId(HORARIO_ID);
            return horario;
        });
        HorarioEntrenamientoCrearRequest request = requestCrearValido();
        request.setHora(hora);
        request.setHoraFin(horaFin);

        return service.crear(USUARIO_ID, request);
    }

    @Test
    void elInicioAntesDeLasQuinceDaErrorYLasQuinceEstaBien() {
        assertThatThrownBy(() -> crearEn("14:59", null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(MENSAJE_FRANJA);
        verify(horarioEntrenamientoDao, never()).crear(any());

        assertThat(crearEn("15:00", null).getHora()).isEqualTo("15:00");
    }

    @Test
    void sinHoraFinElInicioPuedeSerComoMuyTardeLas2259() {
        assertThat(crearEn("22:30", null).getHora()).isEqualTo("22:30");
        assertThat(crearEn("22:59", null).getHora()).isEqualTo("22:59");
        assertThatThrownBy(() -> crearEn("23:00", null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(MENSAJE_FRANJA);
    }

    @Test
    void laHoraFinPuedeSerComoMuyTardeLas2300() {
        assertThat(crearEn("21:30", "23:00").getHoraFin()).isEqualTo("23:00");
        assertThatThrownBy(() -> crearEn("21:30", "23:15")).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(MENSAJE_FRANJA);
    }

    @Test
    void actualizarTambienValidaLaFranja() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("14:30", "Campo Municipal")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(MENSAJE_FRANJA);

        HorarioEntrenamientoActualizarRequest conFin = actualizacion("21:30", "Campo Municipal");
        conFin.setHoraFin("23:15");
        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, conFin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(MENSAJE_FRANJA);

        // No se ha tocado nada
        assertThat(existente.getHora()).isEqualTo("18:00");
        verify(horarioEntrenamientoDao, never()).actualizar(any());
    }

    @Test
    void unPutSinHoraFinConLaFinConservadaFueraDeLaFranjaLaBorra() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setHora("22:00");
        existente.setHoraFin("23:15");   // un horario antiguo con la fin pasada de las 23:00
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("22:00", "Campo Municipal"));

        assertThat(existente.getHoraFin()).isNull();
    }

    @Test
    void unHorarioAntiguoFueraDeLaFranjaSigueListadoEnElCuadranteYSePuedeBorrar() {
        com.mikedev.mutxamelcf.model.TemporadaDTO temporada = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        temporada.setId(5L);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(temporada);
        when(horarioEntrenamientoDao.obtenerEquiposDeTemporada(5L)).thenReturn(List.of(
                new com.mikedev.mutxamelcf.model.EquipoDeHorario(EQUIPO_ID, "Alevín A", "Alevín", "FUTBOL", "1", true)));
        HorarioEntrenamiento antiguo = horarioExistente(2, true);
        antiguo.setHora("14:00");
        antiguo.setTemporadaId(5L);
        when(horarioEntrenamientoDao.obtenerPorTemporada(5L)).thenReturn(List.of(antiguo));
        when(horarioEntrenamientoDao.obtenerLugaresDeTemporada(5L)).thenReturn(List.of());

        var cuadrante = service.cuadranteClub(null);

        assertThat(cuadrante.horarios()).extracting("hora").containsExactly("14:00");

        // Sin editarlo no da error: desactivarlo con DELETE no pasa por la franja
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(antiguo);
        service.eliminar(null, "panel", HORARIO_ID);
        assertThat(antiguo.isActivo()).isFalse();
    }

    // ---------- aviso al equipo ----------

    @Test
    void cadaCambioMarcaElAvisoPendienteDelEquipo() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("19:00", "Campo Municipal"));

        verify(avisoPendienteDao).marcar(eq(EQUIPO_ID), any(java.sql.Timestamp.class));
    }

    @Test
    void unPutSinCambiosNoMarcaAviso() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "Campo Municipal"));

        verify(avisoPendienteDao, never()).marcar(any(), any());
    }

    @Test
    void borrarMarcaElAvisoYDesdeElPanelNoHaceFaltaUsuarioApp() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));

        service.eliminar(null, "admin", HORARIO_ID);

        verify(avisoPendienteDao).marcar(eq(EQUIPO_ID), any(java.sql.Timestamp.class));
    }

    // ---------- cuadrante del club ----------

    @Test
    void elCuadranteDelClubSoloLoVenCoordinadoresYAdmin() {
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.obtenerCuadranteClub(USUARIO_ID, null)).isInstanceOf(SecurityException.class);
    }

    @Test
    void elCuadranteTraeHorariosEquiposSinHorarioYLugares() {
        com.mikedev.mutxamelcf.model.TemporadaDTO temporada = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        temporada.setId(5L);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(temporada);
        when(horarioEntrenamientoDao.obtenerEquiposDeTemporada(5L)).thenReturn(List.of(
                new com.mikedev.mutxamelcf.model.EquipoDeHorario(EQUIPO_ID, "Alevín A", "Alevín", "FUTBOL", "1", true),
                new com.mikedev.mutxamelcf.model.EquipoDeHorario(11L, "Alevín B", "Alevín", "FUTBOL", "2", true)));
        HorarioEntrenamiento activo = horarioExistente(2, true);
        activo.setHoraFin("19:30");
        when(horarioEntrenamientoDao.obtenerPorTemporada(5L)).thenReturn(List.of(activo));
        when(horarioEntrenamientoDao.obtenerLugaresDeTemporada(5L)).thenReturn(List.of("Campo Municipal"));

        var cuadrante = service.obtenerCuadranteClub(USUARIO_ID, null);

        assertThat(cuadrante.temporadaId()).isEqualTo(5L);
        assertThat(cuadrante.horarios()).hasSize(1);
        assertThat(cuadrante.horarios().get(0).equipoNombre()).isEqualTo("Alevín A");
        assertThat(cuadrante.horarios().get(0).horaFin()).isEqualTo("19:30");
        assertThat(cuadrante.equiposSinHorario()).extracting("nombre").containsExactly("Alevín B");
        assertThat(cuadrante.lugares()).containsExactly("Campo Municipal");
    }
    // ---------- observaciones y lugar predefinido ----------

    @Test
    void unPutSinObservacionesConservaLasQueTenia() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setObservaciones("Traer petos");
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "Campo Municipal"));

        assertThat(existente.getObservaciones()).isEqualTo("Traer petos");
    }

    @Test
    void unPutConObservacionesNulasExplicitasLasBorra() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setObservaciones("Traer petos");
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", "Campo Municipal");
        request.setObservaciones(null);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        assertThat(existente.getObservaciones()).isNull();
        verify(sesionEntrenamientoService).actualizarObservacionesFuturasPorHorario(HORARIO_ID, "Traer petos", null);
    }

    @Test
    void masDe500CaracteresDeObservacionesEsError() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", "Campo Municipal");
        request.setObservaciones("x".repeat(501));

        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("500");
        verify(horarioEntrenamientoDao, never()).actualizar(any());
    }

    @Test
    void cambiarSoloLasObservacionesActualizaLasSesionesYNoMarcaAviso() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioExistente(2, true));
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", "Campo Municipal");
        request.setObservaciones("  Traer balones ");

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        verify(sesionEntrenamientoService).actualizarObservacionesFuturasPorHorario(HORARIO_ID, null, "Traer balones");
        verify(avisoPendienteDao, never()).marcar(any(), any());
    }

    @Test
    void elLugarSeGuardaConElTextoExactoDeLaOpcionPredefinida() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "hogar provincial de alicante"));

        assertThat(existente.getLugar()).isEqualTo("Hogar Provincial de Alicante");
    }

    // ---------- zona del campo ----------

    private static final String ELS_OMS_FUTBOL = "Polideportivo Mutxamel \"Els Oms\" Fútbol";

    private HorarioEntrenamientoCrearRequest crearConZona(String lugar, String zona) {
        HorarioEntrenamientoCrearRequest request = requestCrearValido();
        request.setLugar(lugar);
        request.setZona(zona);
        return request;
    }

    private HorarioEntrenamiento crearYDevolver(HorarioEntrenamientoCrearRequest request) {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        org.mockito.ArgumentCaptor<HorarioEntrenamiento> captor = org.mockito.ArgumentCaptor.forClass(HorarioEntrenamiento.class);
        when(horarioEntrenamientoDao.crear(captor.capture())).thenAnswer(i -> {
            HorarioEntrenamiento h = i.getArgument(0);
            h.setId(HORARIO_ID);
            return h;
        });

        service.crear(USUARIO_ID, request);

        return captor.getValue();
    }

    @Test
    void laZonaSeGuardaConElLugarElsOmsFutbol() {
        assertThat(crearYDevolver(crearConZona(ELS_OMS_FUTBOL, "MITAD_1")).getZona()).isEqualTo("MITAD_1");
    }

    @Test
    void laZonaConElLugarEscritoComoOpcionTambienSeGuarda() {
        assertThat(crearYDevolver(crearConZona("polideportivo mutxamel els oms futbol", "CAMPO_ENTERO")).getZona())
                .isEqualTo("CAMPO_ENTERO");
    }

    @Test
    void conOtroLugarLaZonaSeGuardaNullAunqueLleguePuesta() {
        assertThat(crearYDevolver(crearConZona("Hogar Provincial de Alicante", "MITAD_2")).getZona()).isNull();
    }

    @Test
    void sinLugarLaZonaEsNull() {
        assertThat(crearYDevolver(crearConZona(null, "MITAD_2")).getZona()).isNull();
    }

    @Test
    void conFutbolSalaNoHayZona() {
        assertThat(crearYDevolver(crearConZona("Polideportivo Mutxamel \"Els Oms\" Fútbol Sala", "MITAD_1")).getZona())
                .isNull();
    }

    @Test
    void unaZonaInvalidaEs400() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.crear(USUARIO_ID, crearConZona(ELS_OMS_FUTBOL, "MITAD_3")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("zona");
        verify(horarioEntrenamientoDao, never()).crear(any());
    }

    private HorarioEntrenamiento enElsOmsConZona(String zona) {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        existente.setLugar(ELS_OMS_FUTBOL);
        existente.setZona(zona);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        return existente;
    }

    @Test
    void unPutSinZonaConservaLaQueTenia() {
        HorarioEntrenamiento existente = enElsOmsConZona("MITAD_1");

        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", ELS_OMS_FUTBOL));

        assertThat(existente.getZona()).isEqualTo("MITAD_1");
    }

    @Test
    void unPutConZonaNulaExplicitaLaBorra() {
        HorarioEntrenamiento existente = enElsOmsConZona("MITAD_1");
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", ELS_OMS_FUTBOL);
        request.setZona(null);

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        assertThat(existente.getZona()).isNull();
    }

    @Test
    void unPutConOtraZonaLaCambia() {
        HorarioEntrenamiento existente = enElsOmsConZona("MITAD_1");
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", ELS_OMS_FUTBOL);
        request.setZona("CAMPO_ENTERO");

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        assertThat(existente.getZona()).isEqualTo("CAMPO_ENTERO");
    }

    @Test
    void siElLugarDejaDeSerElsOmsFutbolLaZonaSeBorra() {
        HorarioEntrenamiento existente = enElsOmsConZona("MITAD_2");

        // Sin enviar zona: se conservaría, pero ya no hay zona con otro lugar
        service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "Hogar Provincial de Alicante"));

        assertThat(existente.getZona()).isNull();
    }

    @Test
    void cambiarSoloLaZonaNoMarcaAvisoNiTocaLasSesiones() {
        HorarioEntrenamiento existente = enElsOmsConZona("MITAD_1");
        HorarioEntrenamientoActualizarRequest request = actualizacion("18:00", ELS_OMS_FUTBOL);
        request.setZona("MITAD_2");

        service.actualizar(USUARIO_ID, HORARIO_ID, request);

        assertThat(existente.getZona()).isEqualTo("MITAD_2");
        verify(avisoPendienteDao, never()).marcar(any(), any());
        verify(sesionEntrenamientoService, never()).retirarFuturasPorHorario(anyLong(), any());
        verify(sesionEntrenamientoService, never()).actualizarFuturasPorHorario(anyLong(), any(), any(), any(), any(), any(), any());
        verify(sesionEntrenamientoService, never()).actualizarObservacionesFuturasPorHorario(anyLong(), any(), any());
    }

    @Test
    void elCuadranteDelClubDevuelveLaZona() {
        com.mikedev.mutxamelcf.model.TemporadaDTO temporada = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        temporada.setId(5L);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(temporada);
        when(horarioEntrenamientoDao.obtenerEquiposDeTemporada(5L)).thenReturn(List.of(
                new com.mikedev.mutxamelcf.model.EquipoDeHorario(EQUIPO_ID, "Alevín A", "Alevín", "FUTBOL", "1", true)));
        HorarioEntrenamiento h = horarioExistente(2, true);
        h.setLugar(ELS_OMS_FUTBOL);
        h.setZona("MITAD_2");
        when(horarioEntrenamientoDao.obtenerPorTemporada(5L)).thenReturn(List.of(h));
        when(horarioEntrenamientoDao.obtenerLugaresDeTemporada(5L)).thenReturn(List.of(ELS_OMS_FUTBOL));

        var cuadrante = service.obtenerCuadranteClub(USUARIO_ID, null);

        assertThat(cuadrante.horarios().get(0).zona()).isEqualTo("MITAD_2");
    }

    @Test
    void laZonaDeUnHorarioSinZonaEsNullEnLaRespuesta() {
        HorarioEntrenamientoResponse respuesta = null;
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);
        HorarioEntrenamiento existente = horarioExistente(2, true);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);

        respuesta = service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("18:00", "Campo Municipal"));

        assertThat(respuesta.getZona()).isNull();
    }

    // ---------- solo la temporada activa ----------

    private void haciaOtraTemporada(HorarioEntrenamiento horario) {
        com.mikedev.mutxamelcf.model.TemporadaDTO activa = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        activa.setId(5L);
        horario.setTemporadaId(4L);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(activa);
    }

    @Test
    void actualizarUnHorarioDeOtraTemporadaDaError() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        haciaOtraTemporada(existente);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);
        when(equipoGestionDao.esCoordinadorOAdmin(USUARIO_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.actualizar(USUARIO_ID, HORARIO_ID, actualizacion("19:00", "Campo Municipal")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Solo se puede cambiar el horario de la temporada activa.");

        verify(horarioEntrenamientoDao, never()).actualizar(any());
        verify(sesionEntrenamientoService, never()).generarSesiones(any(), any());
    }

    @Test
    void eliminarUnHorarioDeOtraTemporadaDaError() {
        HorarioEntrenamiento existente = horarioExistente(2, true);
        haciaOtraTemporada(existente);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(existente);

        assertThatThrownBy(() -> service.eliminar(null, "admin", HORARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Solo se puede cambiar el horario de la temporada activa.");

        verify(avisoPendienteDao, never()).marcar(any(), any());
    }

    @Test
    void borrarUnHorarioYaInactivoNoRetiraSesionesNiMarcaElCambio() {
        HorarioEntrenamiento inactivo = horarioExistente(2, false);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(inactivo);

        var resultado = service.eliminar(null, "admin", HORARIO_ID);

        assertThat(resultado.resumen()).isEqualTo(com.mikedev.mutxamelcf.model.ResumenHorario.NINGUNO);
        verify(sesionEntrenamientoService, never()).retirarFuturasPorHorario(any(), any());
        verify(horarioEntrenamientoDao, never()).actualizar(any());
        verify(avisoPendienteDao, never()).marcar(any(), any());
    }
}
