package com.mikedev.mutxamelcf.mvc.api;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.CalendarioResponse;
import com.mikedev.mutxamelcf.service.PartidoService;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AppCalendarioControllerTest {

    private static Authentication autenticado(String nombre) {
        Authentication auth = new TestingAuthenticationToken(nombre, null);
        auth.setAuthenticated(true);
        return auth;
    }

    @Test
    void obtenerCalendarioDevuelve401SiNoHayAutenticacion() {
        AppCalendarioController controller = new AppCalendarioController(
                mock(SesionEntrenamientoService.class), mock(PartidoService.class), mock(PeriodoFestivoService.class),
                mock(HorarioEntrenamientoService.class));

        ResponseEntity<?> response = controller.obtenerCalendario(
                1L, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void obtenerCalendarioDevuelve400SiElRangoSuperaElMaximo() {
        // DB-04: sin este limite se podia pedir un rango arbitrariamente
        // grande (p. ej. todo el historico) en una sola llamada.
        SesionEntrenamientoService sesionService = mock(SesionEntrenamientoService.class);
        PartidoService partidoService = mock(PartidoService.class);
        AppCalendarioController controller = new AppCalendarioController(sesionService, partidoService,
                mock(PeriodoFestivoService.class), mock(HorarioEntrenamientoService.class));

        ResponseEntity<?> response = controller.obtenerCalendario(
                1L, LocalDate.of(1900, 1, 1), LocalDate.of(2100, 1, 1), null, autenticado("1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void obtenerCalendarioDelegaEnLosServiciosDentroDelRangoPermitido() {
        SesionEntrenamientoService sesionService = mock(SesionEntrenamientoService.class);
        PartidoService partidoService = mock(PartidoService.class);
        AppCalendarioController controller = new AppCalendarioController(sesionService, partidoService,
                mock(PeriodoFestivoService.class), mock(HorarioEntrenamientoService.class));

        LocalDate desde = LocalDate.of(2026, 1, 1);
        LocalDate hasta = LocalDate.of(2026, 1, 31);

        when(sesionService.obtenerPorEquipoYRango(1L, 1L, desde, hasta)).thenReturn(List.of());
        when(partidoService.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of());

        ResponseEntity<?> response = controller.obtenerCalendario(1L, desde, hasta, null, autenticado("1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isInstanceOf(CalendarioResponse.class);
    }

    @Test
    void obtenerCalendarioConJugadorIdUsaLaVariantePorJugador() {
        SesionEntrenamientoService sesionService = mock(SesionEntrenamientoService.class);
        PartidoService partidoService = mock(PartidoService.class);
        AppCalendarioController controller = new AppCalendarioController(sesionService, partidoService,
                mock(PeriodoFestivoService.class), mock(HorarioEntrenamientoService.class));

        LocalDate desde = LocalDate.of(2026, 1, 1);
        LocalDate hasta = LocalDate.of(2026, 1, 31);

        when(sesionService.obtenerPorEquipoYRangoParaJugador(anyLong(), anyLong(), any(), any(), anyLong()))
                .thenReturn(List.of());
        when(partidoService.obtenerPorEquipoYRangoFechas(1L, desde, hasta)).thenReturn(List.of());

        ResponseEntity<?> response = controller.obtenerCalendario(1L, desde, hasta, 5L, autenticado("1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        org.mockito.Mockito.verify(sesionService).obtenerPorEquipoYRangoParaJugador(1L, 1L, desde, hasta, 5L);
    }

    @Test
    void elCalendarioIncluyeLosFestivosDelEquipoYSiPuedeGestionarElHorario() {
        SesionEntrenamientoService sesionService = mock(SesionEntrenamientoService.class);
        PartidoService partidoService = mock(PartidoService.class);
        PeriodoFestivoService festivos = mock(PeriodoFestivoService.class);
        HorarioEntrenamientoService horarios = mock(HorarioEntrenamientoService.class);
        AppCalendarioController controller = new AppCalendarioController(sesionService, partidoService, festivos,
                horarios);

        LocalDate desde = LocalDate.of(2026, 12, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 31);
        List<com.mikedev.mutxamelcf.model.FestivoEnRango> navidad = List.of(new com.mikedev.mutxamelcf.model.FestivoEnRango(
                "Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6)));

        when(festivos.festivosDeEquipo(1L, desde, hasta)).thenReturn(navidad);
        when(horarios.puedeGestionarHorario(1L)).thenReturn(true);
        when(horarios.puedeGestionarHorario(2L)).thenReturn(false);

        CalendarioResponse coordinador = (CalendarioResponse) controller
                .obtenerCalendario(1L, desde, hasta, null, autenticado("1")).getBody();
        CalendarioResponse entrenador = (CalendarioResponse) controller
                .obtenerCalendario(1L, desde, hasta, null, autenticado("2")).getBody();

        assertThat(coordinador.getFestivos()).isEqualTo(navidad);
        assertThat(coordinador.isPuedeGestionarHorario()).isTrue();
        // Las familias y los entrenadores ven los mismos festivos, pero no pueden editar el horario
        assertThat(entrenador.getFestivos()).isEqualTo(navidad);
        assertThat(entrenador.isPuedeGestionarHorario()).isFalse();
    }
}
