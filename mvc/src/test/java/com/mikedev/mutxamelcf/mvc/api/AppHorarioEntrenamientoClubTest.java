package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;

/** GET /club: solo coordinadores y ADMIN_APP; un entrenador recibe 403. */
class AppHorarioEntrenamientoClubTest {

    private static Authentication usuario(String id) {
        Authentication auth = new TestingAuthenticationToken(id, null);
        auth.setAuthenticated(true);
        return auth;
    }

    @Test
    void unEntrenadorRecibe403() {
        HorarioEntrenamientoService servicio = mock(HorarioEntrenamientoService.class);
        when(servicio.obtenerCuadranteClub(2L, null)).thenThrow(new SecurityException("Solo coordinadores"));

        var respuesta = new AppHorarioEntrenamientoController(servicio).obtenerClub(null, usuario("2"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unCoordinadorRecibeElCuadrante() {
        HorarioEntrenamientoService servicio = mock(HorarioEntrenamientoService.class);
        CuadranteClubResponse cuadrante = new CuadranteClubResponse(5L, List.of(), List.of(), List.of());
        when(servicio.obtenerCuadranteClub(1L, 5L)).thenReturn(cuadrante);

        var respuesta = new AppHorarioEntrenamientoController(servicio).obtenerClub(5L, usuario("1"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isSameAs(cuadrante);
    }

    @Test
    void sinAutenticarRecibe401() {
        var respuesta = new AppHorarioEntrenamientoController(mock(HorarioEntrenamientoService.class))
                .obtenerClub(null, null);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
