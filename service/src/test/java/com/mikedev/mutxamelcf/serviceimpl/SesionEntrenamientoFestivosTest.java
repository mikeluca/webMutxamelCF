package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.dao.SesionEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.SesionEntrenamiento;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoResponse;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** Las sesiones y los periodos festivos: la generación los salta, borrar/cancelar al crear uno, rellenar al quitarlo. */
@ExtendWith(MockitoExtension.class)
class SesionEntrenamientoFestivosTest {

    @Mock
    private SesionEntrenamientoDao sesionDao;
    @Mock
    private HorarioEntrenamientoDao horarioDao;
    @Mock
    private JustificacionFaltaEntrenamientoDao justificacionDao;
    @Mock
    private EquipoGestionDao equipoGestionDao;
    @Mock
    private UsuarioAppVinculoDao vinculoDao;
    @Mock
    private ComunicacionService comunicacionService;
    @Mock
    private EntrenamientoService entrenamientoService;
    @Mock
    private TemporadaService temporadaService;
    @Mock
    private PeriodoFestivoDao periodoFestivoDao;

    private SesionEntrenamientoServiceImpl service;

    private static final Long USUARIO_ID = 1L;
    private static final Long EQUIPO_ID = 10L;
    private static final Long HORARIO_ID = 20L;

    @BeforeEach
    void setUp() {
        service = new SesionEntrenamientoServiceImpl(sesionDao, horarioDao, justificacionDao, equipoGestionDao,
                vinculoDao, comunicacionService, entrenamientoService, temporadaService,
                Clock.fixed(LocalDate.now().atTime(12, 0).atZone(ZoneId.of("Europe/Madrid")).toInstant(),
                        ZoneId.of("Europe/Madrid")),
                AvisosTest.TEXTOS, AvisosTest.idiomas(), periodoFestivoDao);
    }

    private static HorarioEntrenamiento horarioDelDia(DayOfWeekInt dia) {
        HorarioEntrenamiento horario = new HorarioEntrenamiento();
        horario.setId(HORARIO_ID);
        horario.setEquipoId(EQUIPO_ID);
        horario.setDiaSemana(dia.valor);
        horario.setHora("18:00");
        horario.setActivo(true);
        horario.setUsuarioActualizoId(USUARIO_ID);
        return horario;
    }

    /** El día de la semana de hoy, para generar sesiones que empiecen hoy mismo. */
    private record DayOfWeekInt(int valor) {
    }

    private static PeriodoFestivo festivo(String nombre, LocalDate inicio, LocalDate fin) {
        PeriodoFestivo periodo = new PeriodoFestivo();
        periodo.setId(1L);
        periodo.setNombre(nombre);
        periodo.setFechaInicio(inicio);
        periodo.setFechaFin(fin);
        return periodo;
    }

    private static SesionEntrenamiento sesion(long id, LocalDate fecha) {
        SesionEntrenamiento sesion = new SesionEntrenamiento();
        sesion.setId(id);
        sesion.setEquipoId(EQUIPO_ID);
        sesion.setHorarioId(HORARIO_ID);
        sesion.setFecha(fecha);
        sesion.setEstado(SesionEntrenamiento.ESTADO_PROGRAMADA);
        return sesion;
    }

    private static long contarDia(LocalDate desde, LocalDate hasta, int diaSemana) {
        long total = 0;
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            if (f.getDayOfWeek().getValue() == diaSemana) {
                total++;
            }
        }
        return total;
    }

    // ---------- generación ----------

    @Test
    void generarSesionesNoCreaNadaEnLasFechasDeUnFestivo() {
        LocalDate hoy = LocalDate.now();
        int dia = hoy.getDayOfWeek().getValue();
        LocalDate hasta = hoy.plusWeeks(5);

        when(horarioDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioDelDia(new DayOfWeekInt(dia)));
        when(sesionDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);
        // Un festivo que cubre las semanas 1 y 2 (no la de hoy): se salta esos dos días
        when(periodoFestivoDao.obtenerQueAfectanAEquipo(eq(EQUIPO_ID), any(), any()))
                .thenReturn(List.of(festivo("Navidad", hoy.plusDays(1), hoy.plusWeeks(2).plusDays(1))));

        service.generarSesiones(HORARIO_ID, hasta);

        long sinFestivo = contarDia(hoy, hasta, dia) - 2;

        verify(sesionDao, times((int) sinFestivo)).crear(any());
        // Una sola consulta de festivos para todo el rango, no una por fecha
        verify(periodoFestivoDao, times(1)).obtenerQueAfectanAEquipo(eq(EQUIPO_ID), any(), any());
    }

    @Test
    void generarSesionesCreaTodasSiElFestivoNoCaeEnSusFechas() {
        LocalDate hoy = LocalDate.now();
        int dia = hoy.getDayOfWeek().getValue();
        LocalDate hasta = hoy.plusWeeks(3);

        when(horarioDao.obtenerPorId(HORARIO_ID)).thenReturn(horarioDelDia(new DayOfWeekInt(dia)));
        when(sesionDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);
        // El DAO ya filtra por equipo y categoría: un festivo de otra categoría no llega aquí
        when(periodoFestivoDao.obtenerQueAfectanAEquipo(eq(EQUIPO_ID), any(), any())).thenReturn(List.of());

        service.generarSesiones(HORARIO_ID, hasta);

        verify(sesionDao, times((int) contarDia(hoy, hasta, dia))).crear(any());
    }

    // ---------- crear una sesión suelta en festivo ----------

    @Test
    void crearUnaSesionSueltaEnFestivoSePermiteYAvisaDelFestivo() {
        LocalDate fecha = LocalDate.now().plusDays(3);

        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(sesionDao.crear(any(SesionEntrenamiento.class))).thenAnswer(i -> {
            SesionEntrenamiento s = i.getArgument(0);
            s.setId(99L);
            return s;
        });
        when(periodoFestivoDao.obtenerQueAfectanAEquipo(EQUIPO_ID, fecha, fecha))
                .thenReturn(List.of(festivo("Navidad", fecha.minusDays(2), fecha.plusDays(2))));

        SesionEntrenamientoCrearRequest request = new SesionEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setFecha(fecha);
        request.setHora("18:00");

        SesionEntrenamientoResponse respuesta = service.crear(USUARIO_ID, request);

        assertThat(respuesta.getId()).isEqualTo(99L);
        assertThat(respuesta.getEnFestivo()).isEqualTo("Navidad");
        verify(sesionDao).crear(any());
    }

    @Test
    void crearUnaSesionSueltaFueraDeFestivoNoLlevaEnFestivo() {
        LocalDate fecha = LocalDate.now().plusDays(3);

        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(sesionDao.crear(any(SesionEntrenamiento.class))).thenAnswer(i -> i.getArgument(0));

        SesionEntrenamientoCrearRequest request = new SesionEntrenamientoCrearRequest();
        request.setEquipoId(EQUIPO_ID);
        request.setFecha(fecha);

        assertThat(service.crear(USUARIO_ID, request).getEnFestivo()).isNull();
    }

    // ---------- quitar por festivo ----------

    @Test
    void quitarPorFestivoBorraLasSinActividadYCancelaConMotivoLasQueLaTienen() {
        LocalDate hoy = LocalDate.now();
        SesionEntrenamiento sinActividad = sesion(1L, hoy.plusDays(2));
        SesionEntrenamiento conActividad = sesion(2L, hoy.plusDays(9));

        when(sesionDao.obtenerGeneradasProgramadasEnRango(List.of(EQUIPO_ID), hoy.plusDays(1), hoy.plusDays(20)))
                .thenReturn(List.of(sinActividad, conActividad));
        when(sesionDao.obtenerIdsConActividad(List.of(1L, 2L))).thenReturn(Set.of(2L));

        SesionesQuitadasPorFestivo quitadas = service.quitarPorFestivo(List.of(EQUIPO_ID), hoy.plusDays(1),
                hoy.plusDays(20), "Navidad");

        assertThat(quitadas.borradas()).isEqualTo(1);
        assertThat(quitadas.canceladas()).isEqualTo(1);
        assertThat(quitadas.fechasPorEquipo().get(EQUIPO_ID)).containsExactly(hoy.plusDays(2), hoy.plusDays(9));

        verify(sesionDao).cancelar(2L, "Festivo: Navidad");
        verify(sesionDao, never()).cancelar(eq(1L), any());
        verify(sesionDao).eliminarPorIds(List.of(1L));
        verify(justificacionDao).eliminarPorSesionIds(List.of(1L));
        verify(entrenamientoService).eliminarPorSesionEntrenamientoId(1L);
        verify(entrenamientoService).eliminarPorSesionEntrenamientoId(2L);
        // No es una cancelación a mano: no avisa por sí misma (avisa una vez por equipo el servicio de festivos)
        verify(comunicacionService, never()).crearPrivada(any(), any(), anyLong());
    }

    @Test
    void quitarPorFestivoSoloPideLasGeneradasPorHorarioYProgramadasDesdeHoy() {
        LocalDate hoy = LocalDate.now();

        when(sesionDao.obtenerGeneradasProgramadasEnRango(any(), any(), any())).thenReturn(List.of());

        // Un festivo que empezó hace días: solo cuenta desde hoy
        service.quitarPorFestivo(List.of(EQUIPO_ID), hoy.minusDays(5), hoy.plusDays(5), "Navidad");

        verify(sesionDao).obtenerGeneradasProgramadasEnRango(List.of(EQUIPO_ID), hoy, hoy.plusDays(5));
        verify(sesionDao, never()).eliminarPorIds(any());
        verify(sesionDao, never()).cancelar(anyLong(), any());
    }

    @Test
    void quitarPorFestivoNoHaceNadaConUnFestivoYaPasado() {
        LocalDate hoy = LocalDate.now();

        SesionesQuitadasPorFestivo quitadas = service.quitarPorFestivo(List.of(EQUIPO_ID), hoy.minusDays(9),
                hoy.minusDays(2), "Pasado");

        assertThat(quitadas).isEqualTo(SesionesQuitadasPorFestivo.NINGUNA);
        verify(sesionDao, never()).obtenerGeneradasProgramadasEnRango(any(), any(), any());
    }

    // ---------- rellenar huecos ----------

    @Test
    void rellenarHuecosCreaLasQueFaltanSinDuplicarNiRecrearLasCanceladasNiLasQueSiguenSiendoFestivas() {
        LocalDate hoy = LocalDate.now();
        int dia = hoy.plusDays(1).getDayOfWeek().getValue();
        LocalDate primera = hoy.plusDays(1);
        LocalDate segunda = primera.plusWeeks(1);
        LocalDate tercera = primera.plusWeeks(2);
        LocalDate cuarta = primera.plusWeeks(3);

        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(List.of(horarioDelDia(new DayOfWeekInt(dia))));
        // La segunda ya tiene sesión (por ejemplo, cancelada con actividad); la tercera sigue siendo festiva por otro periodo
        when(sesionDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);
        when(sesionDao.existePorHorarioYFecha(HORARIO_ID, segunda)).thenReturn(true);
        when(periodoFestivoDao.obtenerQueAfectanAEquipo(eq(EQUIPO_ID), any(), any()))
                .thenReturn(List.of(festivo("Fiestas", tercera, tercera)));

        int creadas = service.rellenarHuecos(List.of(EQUIPO_ID), primera, cuarta);

        // primera y cuarta: 2
        assertThat(creadas).isEqualTo(2);
        verify(sesionDao, times(2)).crear(any());
    }

    @Test
    void rellenarHuecosNuncaCreaSesionesEnElPasado() {
        LocalDate hoy = LocalDate.now();

        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID))
                .thenReturn(List.of(horarioDelDia(new DayOfWeekInt(hoy.plusDays(1).getDayOfWeek().getValue()))));
        when(sesionDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);
        when(periodoFestivoDao.obtenerQueAfectanAEquipo(eq(EQUIPO_ID), any(), any())).thenReturn(List.of());

        service.rellenarHuecos(List.of(EQUIPO_ID), hoy.minusDays(30), hoy.plusDays(2));

        // Solo mañana: los mismos días de las semanas pasadas del rango no se crean
        verify(sesionDao, times(1)).crear(any());
        verify(sesionDao, never()).crear(org.mockito.ArgumentMatchers.argThat(s -> s.getFecha().isBefore(hoy)));
    }

    // ---------- el entrenador sigue con las sesiones sueltas ----------

    @Test
    void unEntrenadorSinSerCoordinadorSigueCreandoUnaSesionSueltaCancelandoYCambiandoLaHoraOElLugar() {
        LocalDate fecha = LocalDate.now().plusDays(4);
        SesionEntrenamiento existente = sesion(31L, fecha);

        // puedeGestionarEquipo = cuerpo técnico del equipo; esCoordinadorOAdmin nunca se consulta ni hace falta
        when(equipoGestionDao.existeEquipo(EQUIPO_ID)).thenReturn(true);
        when(equipoGestionDao.puedeGestionarEquipo(USUARIO_ID, EQUIPO_ID)).thenReturn(true);
        when(sesionDao.crear(any(SesionEntrenamiento.class))).thenAnswer(i -> i.getArgument(0));
        when(sesionDao.obtenerPorId(31L)).thenReturn(existente);

        SesionEntrenamientoCrearRequest crear = new SesionEntrenamientoCrearRequest();
        crear.setEquipoId(EQUIPO_ID);
        crear.setFecha(fecha);

        assertThat(service.crear(USUARIO_ID, crear).getHorarioId()).isNull();

        com.mikedev.mutxamelcf.model.SesionEntrenamientoActualizarRequest cambio =
                new com.mikedev.mutxamelcf.model.SesionEntrenamientoActualizarRequest();
        cambio.setHora("19:30");
        cambio.setLugar("Campo 2");

        assertThat(service.actualizar(USUARIO_ID, 31L, cambio).getHora()).isEqualTo("19:30");

        service.cancelar(USUARIO_ID, 31L, "Lluvia");

        verify(sesionDao).cancelar(31L, "Lluvia");
        verify(equipoGestionDao, never()).esCoordinadorOAdmin(anyLong());
    }
}
