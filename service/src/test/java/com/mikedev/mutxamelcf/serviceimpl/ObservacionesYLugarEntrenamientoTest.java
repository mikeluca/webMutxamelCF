package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.SesionEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.SesionEntrenamiento;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** Lugar predefinido y observaciones de los entrenamientos: normalización, copia a sesiones y privacidad. */
@ExtendWith(MockitoExtension.class)
class ObservacionesYLugarEntrenamientoTest {

    private static final Long EQUIPO_ID = 10L;
    private static final Long HORARIO_ID = 20L;
    private static final Long ENTRENADOR = 1L;
    private static final Long FAMILIA = 2L;

    private static final Clock RELOJ = Clock.fixed(
            LocalDate.of(2026, 10, 21).atTime(12, 0).atZone(ZoneId.of("Europe/Madrid")).toInstant(),
            ZoneId.of("Europe/Madrid"));

    @Mock private SesionEntrenamientoDao sesionDao;
    @Mock private HorarioEntrenamientoDao horarioDao;
    @Mock private JustificacionFaltaEntrenamientoDao justificacionDao;
    @Mock private EquipoGestionDao equipoGestionDao;
    @Mock private UsuarioAppVinculoDao vinculoDao;
    @Mock private ComunicacionService comunicacionService;
    @Mock private EntrenamientoService entrenamientoService;
    @Mock private TemporadaService temporadaService;
    @Mock private com.mikedev.mutxamelcf.dao.PeriodoFestivoDao periodoFestivoDao;

    private SesionEntrenamientoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SesionEntrenamientoServiceImpl(sesionDao, horarioDao, justificacionDao, equipoGestionDao,
                vinculoDao, comunicacionService, entrenamientoService, temporadaService, RELOJ, AvisosTest.TEXTOS,
                AvisosTest.idiomas(new java.util.HashMap<>()), periodoFestivoDao);
        lenient().when(equipoGestionDao.puedeGestionarEquipo(ENTRENADOR, EQUIPO_ID)).thenReturn(true);
        lenient().when(equipoGestionDao.puedeGestionarEquipo(FAMILIA, EQUIPO_ID)).thenReturn(false);
    }

    private static SesionEntrenamiento sesion(Long id, String observaciones) {
        SesionEntrenamiento s = new SesionEntrenamiento();
        s.setId(id);
        s.setEquipoId(EQUIPO_ID);
        s.setHorarioId(HORARIO_ID);
        s.setFecha(LocalDate.of(2026, 10, 27));
        s.setHora("18:00");
        s.setEstado(SesionEntrenamiento.ESTADO_PROGRAMADA);
        s.setObservaciones(observaciones);
        return s;
    }

    // ---- lugar ----

    @Test
    void elLugarSeNormalizaAlTextoExactoDeLaOpcionIgnorandoMayusculasTildesYEspacios() {
        assertThat(LugaresEntrenamiento.normalizar("  polideportivo mutxamel \"els oms\" futbol  "))
                .isEqualTo("Polideportivo Mutxamel \"Els Oms\" Fútbol");
        assertThat(LugaresEntrenamiento.normalizar("POLIDEPORTIVO MUTXAMEL “ELS OMS” FUTBOL SALA"))
                .isEqualTo("Polideportivo Mutxamel \"Els Oms\" Fútbol Sala");
        assertThat(LugaresEntrenamiento.normalizar("hogar provincial de alicante")).isEqualTo("Hogar Provincial de Alicante");
    }

    @Test
    void unLugarLibreSeRecortaYUnoVacioEsNull() {
        assertThat(LugaresEntrenamiento.normalizar("  Campo de Busot ")).isEqualTo("Campo de Busot");
        assertThat(LugaresEntrenamiento.normalizar("   ")).isNull();
        assertThat(LugaresEntrenamiento.normalizar(null)).isNull();
    }

    @Test
    void unLugarDeMasDe150CaracteresDaError() {
        assertThatThrownBy(() -> LugaresEntrenamiento.normalizar("x".repeat(151)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(LugaresEntrenamiento.normalizar("x".repeat(150))).hasSize(150);
    }

    @Test
    void lasOpcionesPredefinidasSonLasTresEnOrden() {
        assertThat(LugaresEntrenamiento.PREDEFINIDOS).containsExactly(
                "Polideportivo Mutxamel \"Els Oms\" Fútbol",
                "Polideportivo Mutxamel \"Els Oms\" Fútbol Sala",
                "Hogar Provincial de Alicante");
    }

    // ---- observaciones ----

    @Test
    void lasObservacionesSeRecortanLasVaciasSonNullYPasarDe500DaError() {
        assertThat(ObservacionesEntrenamiento.limpiar("  Traer petos ")).isEqualTo("Traer petos");
        assertThat(ObservacionesEntrenamiento.limpiar("   ")).isNull();
        assertThat(ObservacionesEntrenamiento.limpiar(null)).isNull();
        assertThat(ObservacionesEntrenamiento.limpiar("x".repeat(500))).hasSize(500);
        assertThatThrownBy(() -> ObservacionesEntrenamiento.limpiar("x".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Las observaciones no pueden pasar de 500 caracteres");
    }

    // ---- copia al generar y actualización de las futuras ----

    @Test
    void alGenerarSesionesSeCopianLasObservacionesDelHorario() {
        HorarioEntrenamiento h = new HorarioEntrenamiento();
        h.setId(HORARIO_ID);
        h.setEquipoId(EQUIPO_ID);
        h.setDiaSemana(2);
        h.setHora("18:00");
        h.setActivo(true);
        h.setObservaciones("Traer petos");
        when(horarioDao.obtenerPorId(HORARIO_ID)).thenReturn(h);
        when(sesionDao.obtenerUltimaFechaGenerada(HORARIO_ID)).thenReturn(null);
        when(sesionDao.existePorHorarioYFecha(eq(HORARIO_ID), any(LocalDate.class))).thenReturn(false);

        service.generarSesiones(HORARIO_ID, LocalDate.now().plusWeeks(2));

        ArgumentCaptor<SesionEntrenamiento> captor = ArgumentCaptor.forClass(SesionEntrenamiento.class);
        verify(sesionDao, org.mockito.Mockito.atLeastOnce()).crear(captor.capture());
        assertThat(captor.getAllValues()).extracting(SesionEntrenamiento::getObservaciones).containsOnly("Traer petos");
    }

    @Test
    void cambiarLasObservacionesDelHorarioActualizaSoloLasSesionesQueTenianLasAntiguas() {
        SesionEntrenamiento igual = sesion(1L, "Traer petos");
        SesionEntrenamiento aMano = sesion(2L, "Hoy toca físico");
        SesionEntrenamiento vacia = sesion(3L, null);
        when(sesionDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of(igual, aMano, vacia));

        int n = service.actualizarObservacionesFuturasPorHorario(HORARIO_ID, "Traer petos", "Traer balones");

        assertThat(n).isEqualTo(1);
        assertThat(igual.getObservaciones()).isEqualTo("Traer balones");
        assertThat(aMano.getObservaciones()).isEqualTo("Hoy toca físico");
        assertThat(vacia.getObservaciones()).isNull();
        verify(sesionDao, times(1)).actualizar(any());
    }

    @Test
    void sinObservacionesAntiguasSoloCambianLasSesionesSinObservaciones() {
        SesionEntrenamiento vacia = sesion(3L, null);
        SesionEntrenamiento aMano = sesion(2L, "A mano");
        when(sesionDao.obtenerFuturasProgramadasPorHorario(eq(HORARIO_ID), any(LocalDate.class)))
                .thenReturn(List.of(vacia, aMano));

        service.actualizarObservacionesFuturasPorHorario(HORARIO_ID, null, "Nueva");

        assertThat(vacia.getObservaciones()).isEqualTo("Nueva");
        assertThat(aMano.getObservaciones()).isEqualTo("A mano");
    }

    // ---- privacidad ----

    @Test
    void elCuerpoTecnicoVeLasObservacionesDeLaSesionYLaFamiliaNo() {
        when(sesionDao.obtenerPorId(5L)).thenReturn(sesion(5L, "Solo cuerpo técnico"));

        assertThat(service.obtenerPorId(ENTRENADOR, 5L).getObservaciones()).isEqualTo("Solo cuerpo técnico");
        assertThat(service.obtenerPorId(FAMILIA, 5L).getObservaciones()).isNull();
        // Sin usuario conocido, nunca
        assertThat(service.obtenerPorId(5L).getObservaciones()).isNull();
    }

    @Test
    void elRangoDeSesionesSoloLlevaObservacionesParaQuienGestionaElEquipo() {
        LocalDate d = LocalDate.of(2026, 10, 1), h = LocalDate.of(2026, 10, 31);
        when(sesionDao.obtenerPorEquipoYRango(EQUIPO_ID, d, h)).thenReturn(List.of(sesion(5L, "Privado")));

        assertThat(service.obtenerPorEquipoYRango(ENTRENADOR, EQUIPO_ID, d, h))
                .extracting(SesionEntrenamientoResponse::getObservaciones).containsExactly("Privado");
        assertThat(service.obtenerPorEquipoYRango(FAMILIA, EQUIPO_ID, d, h))
                .extracting(SesionEntrenamientoResponse::getObservaciones).containsOnlyNulls();
    }

    @Test
    void elCalendarioDelJugadorNuncaLlevaObservacionesAunqueQuienLoMireGestioneElEquipo() {
        // Un entrenador de otro equipo que es familia: en el equipo de su hijo no gestiona, así que no ve nada
        LocalDate d = LocalDate.of(2026, 10, 1), h = LocalDate.of(2026, 10, 31);
        when(equipoGestionDao.perteneceJugadorAEquipo(anyLong(), eq(EQUIPO_ID))).thenReturn(true);
        when(vinculoDao.tieneVinculoConJugador(FAMILIA.intValue(), 40L)).thenReturn(true);
        when(sesionDao.obtenerPorEquipoYRango(EQUIPO_ID, d, h)).thenReturn(List.of(sesion(5L, "Privado")));

        assertThat(service.obtenerPorEquipoYRangoParaJugador(FAMILIA, EQUIPO_ID, d, h, 40L))
                .extracting(SesionEntrenamientoResponse::getObservaciones).containsOnlyNulls();
    }
}
