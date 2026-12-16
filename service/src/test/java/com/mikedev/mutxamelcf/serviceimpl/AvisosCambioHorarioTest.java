package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioAvisoPendienteDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.service.ComunicacionService;

class AvisosCambioHorarioTest {

    private static final Long EQUIPO_ID = 10L;
    private static final ZoneId ZONA = ZoneId.of("Europe/Madrid");

    private HorarioAvisoPendienteDao pendientes;
    private HorarioEntrenamientoDao horarioDao;
    private EquipoGestionDao equipoDao;
    private ComunicacionService comunicacionService;
    private final Map<Long, String> idiomasPorUsuario = new HashMap<>();
    private AvisosCambioHorario avisos;
    private Clock reloj;

    @BeforeEach
    void setUp() {
        pendientes = mock(HorarioAvisoPendienteDao.class);
        horarioDao = mock(HorarioEntrenamientoDao.class);
        equipoDao = mock(EquipoGestionDao.class);
        comunicacionService = mock(ComunicacionService.class);
        reloj = Clock.fixed(LocalDateTime.of(2026, 10, 21, 12, 0).atZone(ZONA).toInstant(), ZONA);

        avisos = new AvisosCambioHorario(pendientes, horarioDao, equipoDao, comunicacionService, AvisosTest.TEXTOS,
                AvisosTest.idiomas(idiomasPorUsuario), reloj);

        lenient().when(pendientes.obtenerEquiposConCambioAnteriorA(any())).thenReturn(List.of(EQUIPO_ID));
        lenient().when(equipoDao.obtenerNombreEquipo(EQUIPO_ID)).thenReturn("Alevín A");
        lenient().when(equipoDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(1L));
        lenient().when(equipoDao.obtenerUsuariosPorJugador(1L)).thenReturn(List.of(100L));
        lenient().when(equipoDao.obtenerUsuariosFamiliaresPorJugador(1L)).thenReturn(List.of(200L));
        lenient().when(equipoDao.obtenerEntrenadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of(7L, 8L));
    }

    private static HorarioEntrenamiento horario(int dia, String hora, String horaFin, String lugar) {
        HorarioEntrenamiento h = new HorarioEntrenamiento();
        h.setEquipoId(EQUIPO_ID);
        h.setDiaSemana(dia);
        h.setHora(hora);
        h.setHoraFin(horaFin);
        h.setLugar(lugar);
        h.setActivo(true);
        return h;
    }

    private List<HorarioEntrenamiento> ejemplo() {
        return List.of(horario(5, "17:30", null, "Hogar Provincial"), horario(3, "18:00", "19:30", "Els Oms"),
                horario(1, "18:00", "19:30", "Els Oms"));
    }

    @Test
    void elHorarioSeComponeAgrupandoDiasConLaMismaHoraYLugarEnLosTresIdiomas() {
        assertThat(avisos.componerHorario("es", ejemplo()))
                .isEqualTo("lunes y miércoles de 18:00 a 19:30 (Els Oms); viernes a las 17:30 (Hogar Provincial)");
        assertThat(avisos.componerHorario("ca", ejemplo()))
                .isEqualTo("dilluns i dimecres de 18:00 a 19:30 (Els Oms); divendres a les 17:30 (Hogar Provincial)");
        assertThat(avisos.componerHorario("en", ejemplo()))
                .isEqualTo("monday and wednesday from 18:00 to 19:30 (Els Oms); friday at 17:30 (Hogar Provincial)");
    }

    @Test
    void sinLugarNoHayParentesis() {
        assertThat(avisos.componerHorario("es", List.of(horario(2, "18:00", null, null))))
                .isEqualTo("martes a las 18:00");
    }

    @Test
    void variosCambiosSeguidosSalenEnUnSoloAvisoConElHorarioCompletoYSinElAutor() {
        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(ejemplo());
        when(horarioDao.obtenerUltimoUsuarioQueActualizo(EQUIPO_ID)).thenReturn(7L);

        int tratados = avisos.enviarPendientes();

        assertThat(tratados).isEqualTo(1);

        ArgumentCaptor<Comunicacion> captor = ArgumentCaptor.forClass(Comunicacion.class);
        verify(comunicacionService).crearPrivadaDelClub(captor.capture(), anyList(), any());
        assertThat(captor.getValue().getTitulo()).isEqualTo("Horario de entrenamientos");
        assertThat(captor.getValue().getContenido()).isEqualTo("Alevín A: el horario de entrenamientos es ahora "
                + "lunes y miércoles de 18:00 a 19:30 (Els Oms); viernes a las 17:30 (Hogar Provincial).");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Long>> ids = ArgumentCaptor.forClass(List.class);
        verify(comunicacionService).crearPrivadaDelClub(any(), ids.capture(), any());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(100L, 200L, 8L);

        verify(pendientes).eliminarSiNoHayCambiosPosteriores(eq(EQUIPO_ID), any(Timestamp.class));
    }

    @Test
    void elRegistroSeBorraConElMismoLimiteDeLaConsulta() {
        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(ejemplo());

        avisos.enviarPendientes();

        verify(pendientes).eliminarSiNoHayCambiosPosteriores(EQUIPO_ID,
                Timestamp.valueOf(LocalDateTime.of(2026, 10, 21, 11, 50)));
        verify(pendientes, never()).eliminar(any());
    }

    @Test
    void soloSeTomanLosCambiosDeHaceMasDeDiezMinutos() {
        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(ejemplo());

        avisos.enviarPendientes();

        ArgumentCaptor<Timestamp> limite = ArgumentCaptor.forClass(Timestamp.class);
        verify(pendientes).obtenerEquiposConCambioAnteriorA(limite.capture());
        assertThat(limite.getValue()).isEqualTo(Timestamp.valueOf(LocalDateTime.of(2026, 10, 21, 11, 50)));
    }

    @Test
    void sinHorarioActivoElAvisoDiceQueNoHayHorario() {
        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(List.of());

        avisos.enviarPendientes();

        ArgumentCaptor<Comunicacion> captor = ArgumentCaptor.forClass(Comunicacion.class);
        verify(comunicacionService).crearPrivadaDelClub(captor.capture(), anyList(), any());
        assertThat(captor.getValue().getContenido()).isEqualTo("Alevín A: de momento no hay horario de entrenamientos.");
    }

    @Test
    void unEquipoSinJugadoresNoRecibeAvisoPeroSeBorraElRegistro() {
        when(equipoDao.obtenerJugadoresPorEquipo(EQUIPO_ID)).thenReturn(List.of());

        avisos.enviarPendientes();

        verify(comunicacionService, never()).crearPrivadaDelClub(any(), anyList(), any());
        verify(pendientes).eliminarSiNoHayCambiosPosteriores(eq(EQUIPO_ID), any(Timestamp.class));
    }

    @Test
    void siElEnvioFallaSeRegistraYSeBorraElRegistroIgualmente() {
        when(horarioDao.obtenerActivosPorEquipo(EQUIPO_ID)).thenReturn(ejemplo());
        org.mockito.Mockito.doThrow(new RuntimeException("fallo")).when(comunicacionService)
                .crearPrivadaDelClub(any(), anyList(), any());

        avisos.enviarPendientes();

        verify(pendientes).eliminarSiNoHayCambiosPosteriores(eq(EQUIPO_ID), any(Timestamp.class));
    }
}
