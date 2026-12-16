package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.SesionEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.JustificacionFaltaEntrenamiento;
import com.mikedev.mutxamelcf.model.JustificacionFaltaRequest;
import com.mikedev.mutxamelcf.model.JustificacionFaltaResponse;
import com.mikedev.mutxamelcf.model.SesionEntrenamiento;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@ExtendWith(MockitoExtension.class)
class SesionEntrenamientoServiceImplTest {

    @Mock
    private SesionEntrenamientoDao sesionEntrenamientoDao;

    @Mock
    private HorarioEntrenamientoDao horarioEntrenamientoDao;

    @Mock
    private JustificacionFaltaEntrenamientoDao justificacionFaltaEntrenamientoDao;

    @Mock
    private EquipoGestionDao equipoGestionDao;

    @Mock
    private UsuarioAppVinculoDao usuarioAppVinculoDao;

    @Mock
    private ComunicacionService comunicacionService;

    @Mock
    private EntrenamientoService entrenamientoService;

    @Mock
    private TemporadaService temporadaService;

    @Mock
    private com.mikedev.mutxamelcf.dao.PeriodoFestivoDao periodoFestivoDao;

    private SesionEntrenamientoServiceImpl service;

    /** El idioma de cada cuenta (las que no salen aquí, castellano). */
    private final java.util.Map<Long, String> idiomasPorUsuario = new java.util.HashMap<>();

    private static final Long USUARIO_ID = 1L;
    private static final Long EQUIPO_ID = 10L;
    private static final Long HORARIO_ID = 20L;
    private static final Long SESION_ID = 30L;
    private static final Long JUGADOR_ID = 40L;

    @BeforeEach
    void setUp() {
        service = new SesionEntrenamientoServiceImpl(sesionEntrenamientoDao, horarioEntrenamientoDao,
                justificacionFaltaEntrenamientoDao, equipoGestionDao, usuarioAppVinculoDao, comunicacionService,
                entrenamientoService, temporadaService, RELOJ, AvisosTest.TEXTOS, AvisosTest.idiomas(idiomasPorUsuario),
                periodoFestivoDao);
    }

    /** Miércoles 21/10/2026, 12:00 en Madrid. */
    private static final Clock RELOJ = Clock.fixed(
            LocalDate.of(2026, 10, 21).atTime(12, 0).atZone(ZoneId.of("Europe/Madrid")).toInstant(),
            ZoneId.of("Europe/Madrid"));

    // ---------- retirarJustificacion ----------

    private void prepararRetirada(LocalDate fecha, String hora, String estado) {
        SesionEntrenamiento sesion = sesion(fecha, estado);
        sesion.setHora(hora);
        lenient().when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion);
        lenient().when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID))
                .thenReturn(true);
        lenient().when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
    }

    @Test
    void retirarJustificacionDentroDePlazoBorraRestauraYAvisa() {
        prepararRetirada(LocalDate.of(2026, 10, 21), "18:00", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(1);
        when(equipoGestionDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(7L));
        when(equipoGestionDao.obtenerNombreJugador(JUGADOR_ID)).thenReturn("Pablo Gil");

        service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);

        verify(entrenamientoService).restaurarPresenteTrasRetirarJustificacion(SESION_ID, JUGADOR_ID);

        ArgumentCaptor<Comunicacion> captor = ArgumentCaptor.forClass(Comunicacion.class);
        verify(comunicacionService).crearPrivada(captor.capture(), eq(List.of(7L)), eq(USUARIO_ID));
        assertThat(captor.getValue().getContenido())
                .isEqualTo("Pablo Gil ha retirado su justificación: vendrá al entrenamiento del miércoles 21/10.");
    }

    @Test
    void retirarJustificacionFueraDePlazoDaErrorYNoTocaNada() {
        prepararRetirada(LocalDate.of(2026, 10, 21), "11:59", SesionEntrenamiento.ESTADO_PROGRAMADA);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(IllegalArgumentException.class);

        verify(justificacionFaltaEntrenamientoDao, never()).eliminarPorSesionYJugador(anyLong(), anyLong());
        verify(entrenamientoService, never()).restaurarPresenteTrasRetirarJustificacion(anyLong(), anyLong());
        verify(comunicacionService, never()).crearPrivada(any(), any(), anyLong());
    }

    @Test
    void retirarJustificacionSinHoraLegibleLlegaHastaLasCeroHorasDeEseDia() {
        prepararRetirada(LocalDate.of(2026, 10, 21), "tarde", SesionEntrenamiento.ESTADO_PROGRAMADA);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(IllegalArgumentException.class);

        prepararRetirada(LocalDate.of(2026, 10, 22), "tarde", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(1);

        service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);

        verify(entrenamientoService).restaurarPresenteTrasRetirarJustificacion(SESION_ID, JUGADOR_ID);
    }

    @Test
    void retirarJustificacionSinVinculoEs403() {
        SesionEntrenamiento sesion = sesion(LocalDate.of(2026, 10, 22), SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(SecurityException.class);

        verify(justificacionFaltaEntrenamientoDao, never()).eliminarPorSesionYJugador(anyLong(), anyLong());
    }

    @Test
    void retirarJustificacionDeSesionCanceladaOJugadorDeOtroEquipoDaError() {
        prepararRetirada(LocalDate.of(2026, 10, 22), "18:00", SesionEntrenamiento.ESTADO_CANCELADA);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(IllegalArgumentException.class);

        prepararRetirada(LocalDate.of(2026, 10, 22), "18:00", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void retirarJustificacionSinJustificacionPrevia400() {
        prepararRetirada(LocalDate.of(2026, 10, 22), "18:00", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(0);

        assertThatThrownBy(() -> service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID))
                .isInstanceOf(IllegalArgumentException.class);

        verify(entrenamientoService, never()).restaurarPresenteTrasRetirarJustificacion(anyLong(), anyLong());
    }

    @Test
    void retirarJustificacionAvisaUnaSolaVezEnDiezMinutos() {
        prepararRetirada(LocalDate.of(2026, 10, 22), "18:00", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(1);
        when(equipoGestionDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(7L));

        service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);
        service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);

        verify(comunicacionService, times(1)).crearPrivada(any(), any(), anyLong());
    }

    @Test
    void elLimiteDeAvisosDeRetiradaSoloSeAnotaTrasElCommit() {
        prepararRetirada(LocalDate.of(2026, 10, 22), "18:00", SesionEntrenamiento.ESTADO_PROGRAMADA);
        when(justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(1);
        when(equipoGestionDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(7L));

        TransactionSynchronizationManager.initSynchronization();

        try {
            // Una transacción que se deshace: no consta ningún aviso enviado.
            service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.initSynchronization();

            service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);
            verify(comunicacionService, times(2)).crearPrivada(any(), any(), anyLong());

            // Otra que confirma: ahora sí se anota y el siguiente aviso se limita.
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.initSynchronization();

            service.retirarJustificacion(USUARIO_ID, SESION_ID, JUGADOR_ID);
            verify(comunicacionService, times(2)).crearPrivada(any(), any(), anyLong());

        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void elCalendarioDelJugadorIndicaSiPuedeRetirarLaJustificacion() {
        SesionEntrenamiento futura = sesion(LocalDate.of(2026, 10, 21), SesionEntrenamiento.ESTADO_PROGRAMADA);
        futura.setHora("18:00");

        SesionEntrenamiento pasada = sesion(LocalDate.of(2026, 10, 21), SesionEntrenamiento.ESTADO_PROGRAMADA);
        pasada.setId(31L);
        pasada.setHora("09:00");

        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(sesionEntrenamientoDao.obtenerPorEquipoYRango(any(), any(), any())).thenReturn(List.of(futura, pasada));

        JustificacionFaltaEntrenamiento justificacion = new JustificacionFaltaEntrenamiento();
        justificacion.setMotivo("Examen");
        when(justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(any(), eq(JUGADOR_ID)))
                .thenReturn(justificacion);

        List<SesionEntrenamientoResponse> sesiones = service.obtenerPorEquipoYRangoParaJugador(
                USUARIO_ID, EQUIPO_ID, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), JUGADOR_ID);

        assertThat(sesiones).extracting(SesionEntrenamientoResponse::isPuedeRetirarJustificacion)
                .containsExactly(true, false);
    }

    private static HorarioEntrenamiento horario(int diaSemana, boolean activo) {
        HorarioEntrenamiento horario = new HorarioEntrenamiento();
        horario.setId(HORARIO_ID);
        horario.setEquipoId(EQUIPO_ID);
        horario.setDiaSemana(diaSemana);
        horario.setHora("18:00");
        horario.setLugar("Campo Municipal");
        horario.setActivo(activo);
        return horario;
    }

    private static SesionEntrenamiento sesion(LocalDate fecha, String estado) {
        SesionEntrenamiento sesion = new SesionEntrenamiento();
        sesion.setId(SESION_ID);
        sesion.setEquipoId(EQUIPO_ID);
        sesion.setHorarioId(HORARIO_ID);
        sesion.setFecha(fecha);
        sesion.setHora("18:00");
        sesion.setLugar("Campo Municipal");
        sesion.setEstado(estado);
        return sesion;
    }

    // ---------- generarSesiones ----------

    @Test
    void generarSesionesNoHaceNadaSiElHorarioNoExiste() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(null);

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusMonths(2));

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void generarSesionesNoHaceNadaSiElHorarioEstaInactivo() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, false));

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusMonths(2));

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void generarSesionesNoGeneraNadaParaUnHorarioDeOtraTemporada() {
        HorarioEntrenamiento antiguo = horario(2, true);
        antiguo.setTemporadaId(1L);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(antiguo);
        com.mikedev.mutxamelcf.model.TemporadaDTO activa = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        activa.setId(2L);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(activa);

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusMonths(2));

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void generarSesionesSiGeneraParaUnHorarioDeLaTemporadaActiva() {
        HorarioEntrenamiento actual = horario(2, true);
        actual.setTemporadaId(2L);
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(actual);
        com.mikedev.mutxamelcf.model.TemporadaDTO activa = new com.mikedev.mutxamelcf.model.TemporadaDTO();
        activa.setId(2L);
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(activa);
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);

        LocalDate hasta = LocalDate.now().plusWeeks(3);
        service.generarSesiones(HORARIO_ID, hasta);

        verify(sesionEntrenamientoDao, times((int) contarMartes(LocalDate.now(), hasta))).crear(any());
    }

    @Test
    void generarSesionesCreaUnaSesionPorCadaSemanaHastaLaFechaLimite() {
        /*
         * Horario en martes (DayOfWeek=2). Generamos desde hoy hasta
         * dentro de 3 semanas: debe crear entre 3 y 4 sesiones (una por
         * cada martes del rango), ninguna repetida, y todas en martes.
         */
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);

        LocalDate hasta = LocalDate.now().plusWeeks(3);

        service.generarSesiones(HORARIO_ID, hasta);

        verify(sesionEntrenamientoDao, times((int) contarMartes(LocalDate.now(), hasta))).crear(any());
    }

    @Test
    void generarSesionesNoGeneraMasAllaDelFinDeLaTemporadaActiva() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);

        LocalDate finTemporada = LocalDate.now().plusWeeks(2);
        when(temporadaService.obtenerFechaFinTemporadaActiva()).thenReturn(finTemporada);

        // Se piden 10 semanas, pero la temporada acaba en 2.
        service.generarSesiones(HORARIO_ID, LocalDate.now().plusWeeks(10));

        verify(sesionEntrenamientoDao, times((int) contarMartes(LocalDate.now(), finTemporada))).crear(any());
    }

    @Test
    void generarSesionesNoGeneraNadaSiLaTemporadaActivaYaHaTerminado() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(temporadaService.obtenerFechaFinTemporadaActiva()).thenReturn(LocalDate.now().minusDays(1));

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusWeeks(10));

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void crearUnaSesionSueltaDespuesDelFinDeTemporadaLanzaExcepcion() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(temporadaService.obtenerFechaFinTemporadaActiva()).thenReturn(LocalDate.now().plusDays(5));

        SesionEntrenamientoCrearRequest request = new SesionEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setFecha(LocalDate.now().plusDays(6));

        assertThatThrownBy(() -> service.crear(USUARIO_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("final de la temporada");

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    private static long contarMartes(LocalDate desde, LocalDate hasta) {
        long total = 0;
        LocalDate fecha = desde;
        while (!fecha.isAfter(hasta)) {
            if (fecha.getDayOfWeek() == DayOfWeek.TUESDAY) {
                total++;
            }
            fecha = fecha.plusDays(1);
        }
        return total;
    }

    @Test
    void generarSesionesNoDuplicaUnaFechaYaGenerada() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(true);

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusWeeks(2));

        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void generarSesionesNoHaceNadaSiLaUltimaFechaGeneradaYaCubreElRangoPedido() {
        LocalDate ultimaGenerada = LocalDate.now().plusWeeks(1);

        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(ultimaGenerada);

        // Se pide generar solo hasta la fecha ya cubierta: no hay nada
        // nuevo que generar (desde > hasta), así que ni se consulta si
        // ya existe una sesión para ninguna fecha.
        service.generarSesiones(HORARIO_ID, ultimaGenerada);

        verify(sesionEntrenamientoDao, never()).existePorHorarioYFecha(anyLong(), any(LocalDate.class));
        verify(sesionEntrenamientoDao, never()).crear(any());
    }

    @Test
    void generarSesionesCreaElEntrenamientoAutomaticoConElUsuarioQueActualizoElHorario() {
        HorarioEntrenamiento horario = horario(2, true);
        horario.setUsuarioActualizoId(777L);

        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario);
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);

        LocalDate hasta = LocalDate.now().plusWeeks(1);

        service.generarSesiones(HORARIO_ID, hasta);

        verify(entrenamientoService, times((int) contarMartes(LocalDate.now(), hasta))).crearAutomaticoParaSesion(
                any(), eq(EQUIPO_ID), any(LocalDate.class), eq(777L));
        verify(equipoGestionDao, never()).obtenerCoordinadores();
    }

    @Test
    void generarSesionesUsaElPrimerCoordinadorSiElHorarioNoTieneUsuarioActualizo() {
        HorarioEntrenamiento horario = horario(2, true);
        horario.setUsuarioActualizoId(null);

        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario);
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);
        when(equipoGestionDao.obtenerCoordinadores()).thenReturn(List.of(555L));

        LocalDate hasta = LocalDate.now().plusWeeks(1);

        service.generarSesiones(HORARIO_ID, hasta);

        verify(entrenamientoService, times((int) contarMartes(LocalDate.now(), hasta))).crearAutomaticoParaSesion(
                any(), eq(EQUIPO_ID), any(LocalDate.class), eq(555L));
    }

    @Test
    void generarSesionesNoLlamaAlEntrenamientoAutomaticoSiLaSesionYaExiste() {
        when(horarioEntrenamientoDao.obtenerPorId(HORARIO_ID)).thenReturn(horario(2, true));
        when(sesionEntrenamientoDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionEntrenamientoDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(true);

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusWeeks(2));

        verify(entrenamientoService, never()).crearAutomaticoParaSesion(any(), any(), any(), any());
    }

    // ---------- crear (sesión suelta) ----------

    @Test
    void crearUnaSesionSueltaCreaAutomaticamenteElEntrenamientoConElUsuarioCreador() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");

        when(sesionEntrenamientoDao.crear(any(SesionEntrenamiento.class))).thenAnswer(invocation -> {
            SesionEntrenamiento sesion = invocation.getArgument(0);
            sesion.setId(SESION_ID);
            return sesion;
        });

        SesionEntrenamientoCrearRequest request = new SesionEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setFecha(LocalDate.now().plusDays(3));
        request.setHora("19:00");
        request.setLugar("Campo Municipal");

        service.crear(USUARIO_ID, request);

        verify(entrenamientoService).crearAutomaticoParaSesion(SESION_ID, EQUIPO_ID, request.getFecha(), USUARIO_ID);
    }

    @Test
    void unaSesionSueltaPuedeSerAMediaMananaFueraDeLaFranjaDelHorarioSemanal() {
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");
        when(sesionEntrenamientoDao.crear(any(SesionEntrenamiento.class))).thenAnswer(invocation -> {
            SesionEntrenamiento sesion = invocation.getArgument(0);
            sesion.setId(SESION_ID);
            return sesion;
        });

        SesionEntrenamientoCrearRequest request = new SesionEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setFecha(LocalDate.now().plusDays(3));
        request.setHora("10:00");
        request.setHoraFin("11:30");

        service.crear(USUARIO_ID, request);

        verify(sesionEntrenamientoDao).crear(org.mockito.ArgumentMatchers.argThat(
                s -> "10:00".equals(s.getHora()) && "11:30".equals(s.getHoraFin())));
    }

    // ---------- cancelar ----------

    @Test
    void cancelarLanzaExcepcionSinPermiso() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion(LocalDate.now().plusDays(1),
                SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.cancelar(USUARIO_ID, SESION_ID, "Lluvia"))
                .isInstanceOf(SecurityException.class);

        verify(sesionEntrenamientoDao, never()).cancelar(anyLong(), anyString());
    }

    @Test
    void cancelarLanzaExcepcionSiElMotivoEstaVacio() {
        assertThatThrownBy(() -> service.cancelar(USUARIO_ID, SESION_ID, "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("motivo");

        verify(sesionEntrenamientoDao, never()).cancelar(anyLong(), anyString());
    }

    @Test
    void cancelarCancelaLaSesionYNotificaAJugadoresYFamiliares() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion(LocalDate.now().plusDays(1),
                SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(equipoGestionDao.obtenerUsuariosPorJugador(JUGADOR_ID)).thenReturn(List.of(100L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(JUGADOR_ID)).thenReturn(List.of(200L));

        service.cancelar(USUARIO_ID, SESION_ID, "Lluvia");

        verify(sesionEntrenamientoDao).cancelar(SESION_ID, "Lluvia");
        verify(comunicacionService).crearPrivada(any(), eq(List.of(100L)), eq(USUARIO_ID));
        verify(comunicacionService).crearPrivada(any(), eq(List.of(200L)), eq(USUARIO_ID));
        verify(entrenamientoService).eliminarPorSesionEntrenamientoId(SESION_ID);
    }

    // ---------- retirarFuturasPorHorario / actualizarFuturasPorHorario ----------

    @Test
    void retirarFuturasPorHorarioBorraLasQueNoTienenActividadYCancelaLasQueSi() {
        SesionEntrenamiento sinActividad = sesion(LocalDate.of(2026, 10, 28), SesionEntrenamiento.ESTADO_PROGRAMADA);
        sinActividad.setId(31L);
        SesionEntrenamiento conActividad = sesion(LocalDate.of(2026, 11, 4), SesionEntrenamiento.ESTADO_PROGRAMADA);
        conActividad.setId(32L);

        when(sesionEntrenamientoDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of(sinActividad, conActividad));
        when(sesionEntrenamientoDao.obtenerIdsConActividad(List.of(31L, 32L))).thenReturn(java.util.Set.of(32L));

        var quitadas = service.retirarFuturasPorHorario(HORARIO_ID, "Cambio de horario");

        assertThat(quitadas.borradas()).isEqualTo(1);
        assertThat(quitadas.canceladas()).isEqualTo(1);
        verify(sesionEntrenamientoDao).cancelar(32L, "Cambio de horario");
        verify(sesionEntrenamientoDao).eliminarPorIds(List.of(31L));
        verify(justificacionFaltaEntrenamientoDao).eliminarPorSesionIds(List.of(31L));
        verify(entrenamientoService).eliminarPorSesionEntrenamientoId(31L);
        verify(entrenamientoService).eliminarPorSesionEntrenamientoId(32L);
    }

    @Test
    void retirarFuturasPorHorarioNoTocaLaDeHoyCuyaHoraYaHaPasado() {
        // Hoy es el 21/10 a las 12:00: la de las 11:00 ya ha empezado; la de las 18:00 no
        SesionEntrenamiento pasada = sesion(LocalDate.of(2026, 10, 21), SesionEntrenamiento.ESTADO_PROGRAMADA);
        pasada.setId(31L);
        pasada.setHora("11:00");
        SesionEntrenamiento porVenir = sesion(LocalDate.of(2026, 10, 21), SesionEntrenamiento.ESTADO_PROGRAMADA);
        porVenir.setId(32L);

        when(sesionEntrenamientoDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of(pasada, porVenir));
        when(sesionEntrenamientoDao.obtenerIdsConActividad(List.of(32L))).thenReturn(java.util.Set.of());

        service.retirarFuturasPorHorario(HORARIO_ID, "Cambio de horario");

        verify(sesionEntrenamientoDao).eliminarPorIds(List.of(32L));
    }

    @Test
    void retirarFuturasPorHorarioNoHaceNadaSiNoHaySesiones() {
        when(sesionEntrenamientoDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of());

        var quitadas = service.retirarFuturasPorHorario(HORARIO_ID, "Cambio de horario");

        assertThat(quitadas.borradas()).isZero();
        assertThat(quitadas.canceladas()).isZero();
        verify(entrenamientoService, never()).eliminarPorSesionEntrenamientoId(any());
        verify(sesionEntrenamientoDao, never()).eliminarPorIds(any());
    }

    @Test
    void actualizarFuturasPorHorarioCambiaLasNoEditadasYDejaLasEditadasALaMano() {
        SesionEntrenamiento sinEditar = sesion(LocalDate.of(2026, 10, 28), SesionEntrenamiento.ESTADO_PROGRAMADA);
        sinEditar.setId(31L);
        SesionEntrenamiento editada = sesion(LocalDate.of(2026, 11, 4), SesionEntrenamiento.ESTADO_PROGRAMADA);
        editada.setId(32L);
        editada.setHora("19:30");

        when(sesionEntrenamientoDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of(sinEditar, editada));

        int actualizadas = service.actualizarFuturasPorHorario(HORARIO_ID, "18:00", null, "Campo Municipal", "19:00",
                "20:30", "Els Oms");

        assertThat(actualizadas).isEqualTo(1);
        assertThat(sinEditar.getHora()).isEqualTo("19:00");
        assertThat(sinEditar.getHoraFin()).isEqualTo("20:30");
        assertThat(sinEditar.getLugar()).isEqualTo("Els Oms");
        assertThat(editada.getHora()).isEqualTo("19:30");
        verify(sesionEntrenamientoDao).actualizar(sinEditar);
        verify(sesionEntrenamientoDao, never()).actualizar(editada);
    }

    // ---------- justificar ----------

    @Test
    void justificarLanzaExcepcionSiLaSesionEstaCancelada() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_CANCELADA));

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);
        request.setMotivo("Lesión");

        assertThatThrownBy(() -> service.justificar(USUARIO_ID, SESION_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cancelado");
    }

    @Test
    void justificarLanzaExcepcionSiLaSesionYaHaPasado() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().minusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);

        assertThatThrownBy(() -> service.justificar(USUARIO_ID, SESION_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pasado");
    }

    @Test
    void justificarLanzaExcepcionSiElUsuarioNoEstaVinculadoAlJugador() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(false);

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);

        assertThatThrownBy(() -> service.justificar(USUARIO_ID, SESION_ID, request))
                .isInstanceOf(SecurityException.class);

        verify(justificacionFaltaEntrenamientoDao, never()).crear(any());
    }

    @Test
    void justificarCreaUnaNuevaJustificacionSiNoExisteTodavia() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(null);
        when(equipoGestionDao.obtenerNombreJugador(JUGADOR_ID)).thenReturn("Jugador Uno");

        when(justificacionFaltaEntrenamientoDao.crear(any(JustificacionFaltaEntrenamiento.class)))
                .thenAnswer(invocation -> {
                    JustificacionFaltaEntrenamiento justificacion = invocation.getArgument(0);
                    justificacion.setId(99L);
                    return justificacion;
                });

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);
        request.setMotivo("Lesión");

        JustificacionFaltaResponse respuesta = service.justificar(USUARIO_ID, SESION_ID, request);

        assertThat(respuesta.getId()).isEqualTo(99L);
        assertThat(respuesta.getJugador()).isEqualTo("Jugador Uno");
        assertThat(respuesta.getMotivo()).isEqualTo("Lesión");

        verify(justificacionFaltaEntrenamientoDao, never()).actualizar(any());
        verify(entrenamientoService).sincronizarEstadoPorJustificacion(SESION_ID, JUGADOR_ID, "FALTA_JUSTIFICADA");
    }

    @Test
    void justificarAvisaALosEntrenadoresDelEquipo() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(null);
        when(equipoGestionDao.obtenerNombreJugador(JUGADOR_ID)).thenReturn("Jugador Uno");
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevín A");
        when(equipoGestionDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(200L, 201L));

        when(justificacionFaltaEntrenamientoDao.crear(any(JustificacionFaltaEntrenamiento.class)))
                .thenAnswer(invocation -> {
                    JustificacionFaltaEntrenamiento justificacion = invocation.getArgument(0);
                    justificacion.setId(99L);
                    return justificacion;
                });

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);
        request.setMotivo("Lesión");

        service.justificar(USUARIO_ID, SESION_ID, request);

        var comunicacionCaptor = org.mockito.ArgumentCaptor.forClass(
                com.mikedev.mutxamelcf.model.Comunicacion.class);

        var pushCaptor = org.mockito.ArgumentCaptor.forClass(
                com.mikedev.mutxamelcf.model.OpcionesPushComunicacion.class);

        verify(comunicacionService).crearPrivada(
                comunicacionCaptor.capture(), eq(List.of(200L, 201L)), eq(USUARIO_ID), pushCaptor.capture());

        assertThat(comunicacionCaptor.getValue().getContenido())
                .contains("Jugador Uno")
                .contains("Alevín A")
                .endsWith("\n\nMotivo: Lesión");
        // El motivo solo va en la bandeja, nunca en el push.
        assertThat(pushCaptor.getValue().contenidoPush()).contains("Jugador Uno").doesNotContain("Lesión")
                .doesNotContain("Motivo");
    }

    @Test
    void justificarNoAvisaANadieSiElEquipoNoTieneEntrenadores() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(SESION_ID, JUGADOR_ID)).thenReturn(null);
        when(equipoGestionDao.obtenerNombreJugador(JUGADOR_ID)).thenReturn("Jugador Uno");
        when(equipoGestionDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of());

        when(justificacionFaltaEntrenamientoDao.crear(any(JustificacionFaltaEntrenamiento.class)))
                .thenAnswer(invocation -> {
                    JustificacionFaltaEntrenamiento justificacion = invocation.getArgument(0);
                    justificacion.setId(99L);
                    return justificacion;
                });

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);
        request.setMotivo("Lesión");

        service.justificar(USUARIO_ID, SESION_ID, request);

        verify(comunicacionService, never()).crearPrivada(any(), any(), any());
    }

    @Test
    void justificarActualizaLaJustificacionExistenteEnVezDeDuplicar() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);

        JustificacionFaltaEntrenamiento existente = new JustificacionFaltaEntrenamiento();
        existente.setId(55L);
        existente.setSesionId(SESION_ID);
        existente.setJugadorId(JUGADOR_ID);
        existente.setMotivo("Motivo antiguo");

        when(justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(SESION_ID, JUGADOR_ID))
                .thenReturn(existente);

        JustificacionFaltaRequest request = new JustificacionFaltaRequest();
        request.setJugadorId(JUGADOR_ID);
        request.setMotivo("Motivo nuevo");

        JustificacionFaltaResponse respuesta = service.justificar(USUARIO_ID, SESION_ID, request);

        assertThat(respuesta.getId()).isEqualTo(55L);
        assertThat(respuesta.getMotivo()).isEqualTo("Motivo nuevo");

        verify(justificacionFaltaEntrenamientoDao).actualizar(existente);
        verify(justificacionFaltaEntrenamientoDao, never()).crear(any());
        verify(entrenamientoService).sincronizarEstadoPorJustificacion(SESION_ID, JUGADOR_ID, "FALTA_JUSTIFICADA");
    }

    // ---------- obtenerJustificaciones ----------

    @Test
    void obtenerJustificacionesLanzaExcepcionSinPermiso() {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(
                sesion(LocalDate.now().plusDays(1), SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.obtenerJustificaciones(USUARIO_ID, SESION_ID))
                .isInstanceOf(SecurityException.class);
    }

    // ---------- obtenerPorEquipoYRangoParaJugador (asistencia) ----------

    @Test
    void obtenerPorEquipoYRangoParaJugadorRellenaLaAsistenciaDeUnaSesionPasada() {
        LocalDate desde = LocalDate.now().minusDays(10);
        LocalDate hasta = LocalDate.now().plusDays(10);

        SesionEntrenamiento sesionPasada = sesion(LocalDate.now().minusDays(2), SesionEntrenamiento.ESTADO_PROGRAMADA);

        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(sesionEntrenamientoDao.obtenerPorEquipoYRango(EQUIPO_ID, desde, hasta)).thenReturn(List.of(sesionPasada));
        when(entrenamientoService.obtenerEstadoAsistencia(SESION_ID, JUGADOR_ID)).thenReturn("FALTA");

        List<SesionEntrenamientoResponse> respuesta = service.obtenerPorEquipoYRangoParaJugador(
                USUARIO_ID, EQUIPO_ID, desde, hasta, JUGADOR_ID);

        assertThat(respuesta.get(0).getAsistencia()).isEqualTo("FALTA");
    }

    @Test
    void obtenerPorEquipoYRangoParaJugadorNoConsultaLaAsistenciaDeUnaSesionFutura() {
        LocalDate desde = LocalDate.now().minusDays(10);
        LocalDate hasta = LocalDate.now().plusDays(10);

        SesionEntrenamiento sesionFutura = sesion(LocalDate.now().plusDays(3), SesionEntrenamiento.ESTADO_PROGRAMADA);

        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(sesionEntrenamientoDao.obtenerPorEquipoYRango(EQUIPO_ID, desde, hasta)).thenReturn(List.of(sesionFutura));

        List<SesionEntrenamientoResponse> respuesta = service.obtenerPorEquipoYRangoParaJugador(
                USUARIO_ID, EQUIPO_ID, desde, hasta, JUGADOR_ID);

        assertThat(respuesta.get(0).getAsistencia()).isNull();
        verify(entrenamientoService, never()).obtenerEstadoAsistencia(any(), any());
    }

    @Test
    void obtenerPorEquipoYRangoParaJugadorConsultaLaAsistenciaDeLaSesionDeHoy() {
        LocalDate desde = LocalDate.now().minusDays(10);
        LocalDate hasta = LocalDate.now().plusDays(10);

        SesionEntrenamiento sesionDeHoy = sesion(LocalDate.now(), SesionEntrenamiento.ESTADO_PROGRAMADA);

        when(equipoGestionDao.perteneceJugadorAEquipo(JUGADOR_ID, EQUIPO_ID)).thenReturn(true);
        when(usuarioAppVinculoDao.tieneVinculoConJugador(USUARIO_ID.intValue(), JUGADOR_ID)).thenReturn(true);
        when(sesionEntrenamientoDao.obtenerPorEquipoYRango(EQUIPO_ID, desde, hasta)).thenReturn(List.of(sesionDeHoy));
        when(entrenamientoService.obtenerEstadoAsistencia(SESION_ID, JUGADOR_ID)).thenReturn("PRESENTE");

        List<SesionEntrenamientoResponse> respuesta = service.obtenerPorEquipoYRangoParaJugador(
                USUARIO_ID, EQUIPO_ID, desde, hasta, JUGADOR_ID);

        assertThat(respuesta.get(0).getAsistencia()).isEqualTo("PRESENTE");
    }

    @Test
    void laCancelacionSaleEnElIdiomaDeCadaCuentaConElMotivoLimpioEnLosDosCanales() {
        LocalDate fecha = LocalDate.now().plusDays(1);
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion(fecha,
                SesionEntrenamiento.ESTADO_PROGRAMADA));
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(equipoGestionDao.obtenerUsuariosPorJugador(JUGADOR_ID)).thenReturn(List.of(100L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(JUGADOR_ID)).thenReturn(List.of(200L, 201L));
        idiomasPorUsuario.put(200L, "ca");
        idiomasPorUsuario.put(201L, "en");

        // Espacios y puntos finales sobrantes del motivo que escribe el entrenador.
        service.cancelar(USUARIO_ID, SESION_ID, "  Lluvia intensa. . ");

        org.mockito.ArgumentCaptor<com.mikedev.mutxamelcf.model.Comunicacion> avisos = org.mockito.ArgumentCaptor
                .forClass(com.mikedev.mutxamelcf.model.Comunicacion.class);
        verify(comunicacionService, org.mockito.Mockito.times(3)).crearPrivada(avisos.capture(), any(), eq(USUARIO_ID));

        assertThat(avisos.getAllValues().get(0).getTitulo()).isEqualTo("Entrenamiento cancelado");
        assertThat(avisos.getAllValues().get(0).getContenido()).isEqualTo("Se ha cancelado el entrenamiento de Alevin A"
                + " del " + AvisosTest.TEXTOS.fecha("es", fecha) + " a las 18:00.\n\nMotivo: Lluvia intensa");
        assertThat(avisos.getAllValues().get(1).getTitulo()).isEqualTo("Entrenament cancel·lat");
        assertThat(avisos.getAllValues().get(1).getContenido()).isEqualTo("S'ha cancel·lat l'entrenament de Alevin A"
                + " del " + AvisosTest.TEXTOS.fecha("ca", fecha) + " a les 18:00.\n\nMotiu: Lluvia intensa");
        assertThat(avisos.getAllValues().get(2).getTitulo()).isEqualTo("Training cancelled");
        assertThat(avisos.getAllValues().get(2).getContenido()).isEqualTo("The Alevin A training session on "
                + AvisosTest.TEXTOS.fecha("en", fecha) + " at 18:00 has been cancelled.\n\nReason: Lluvia intensa");
    }

    private void prepararCancelacionConUnaCuenta(SesionEntrenamiento sesion) {
        when(sesionEntrenamientoDao.obtenerPorId(SESION_ID)).thenReturn(sesion);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevin A");
        when(equipoGestionDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(JUGADOR_ID));
        when(equipoGestionDao.obtenerUsuariosPorJugador(JUGADOR_ID)).thenReturn(List.of(100L));
        when(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(JUGADOR_ID)).thenReturn(List.of());
    }

    @Test
    void laCancelacionDeUnaSesionSinHoraUsaElTextoSinHora() {
        LocalDate fecha = LocalDate.now().plusDays(1);
        SesionEntrenamiento sinHora = sesion(fecha, SesionEntrenamiento.ESTADO_PROGRAMADA);
        sinHora.setHora(null);
        prepararCancelacionConUnaCuenta(sinHora);

        service.cancelar(USUARIO_ID, SESION_ID, "Campo cerrado");

        org.mockito.ArgumentCaptor<com.mikedev.mutxamelcf.model.Comunicacion> aviso = org.mockito.ArgumentCaptor
                .forClass(com.mikedev.mutxamelcf.model.Comunicacion.class);
        verify(comunicacionService).crearPrivada(aviso.capture(), eq(List.of(100L)), eq(USUARIO_ID));

        assertThat(aviso.getValue().getContenido()).isEqualTo("Se ha cancelado el entrenamiento de Alevin A del "
                + AvisosTest.TEXTOS.fecha("es", fecha) + ".\n\nMotivo: Campo cerrado");
    }

    @Test
    void siDelMotivoSoloQuedanPuntosNoSeAnadeElParrafoDeMotivo() {
        LocalDate fecha = LocalDate.now().plusDays(1);
        prepararCancelacionConUnaCuenta(sesion(fecha, SesionEntrenamiento.ESTADO_PROGRAMADA));

        service.cancelar(USUARIO_ID, SESION_ID, " .. ");

        org.mockito.ArgumentCaptor<com.mikedev.mutxamelcf.model.Comunicacion> aviso = org.mockito.ArgumentCaptor
                .forClass(com.mikedev.mutxamelcf.model.Comunicacion.class);
        verify(comunicacionService).crearPrivada(aviso.capture(), eq(List.of(100L)), eq(USUARIO_ID));

        assertThat(aviso.getValue().getContenido()).doesNotContain("Motivo").doesNotContain("\n\n");
    }
}
