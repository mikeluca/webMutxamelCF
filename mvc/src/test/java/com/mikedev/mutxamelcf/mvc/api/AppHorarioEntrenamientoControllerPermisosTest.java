package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;

/** El horario semanal: un entrenador lo consulta (200) pero POST, PUT y DELETE le dan 403 con el mensaje del servidor. */
class AppHorarioEntrenamientoControllerPermisosTest {

    private static final String MENSAJE = "El horario semanal lo gestionan los coordinadores. "
            + "Puedes cancelar un entrenamiento o crear uno suelto.";

    private static Authentication usuario(String id) {
        Authentication auth = new TestingAuthenticationToken(id, null);
        auth.setAuthenticated(true);
        return auth;
    }

    @Test
    void unEntrenadorConsultaPeroNoCreaNiEditaNiBorra() {
        HorarioEntrenamientoService servicio = mock(HorarioEntrenamientoService.class);
        AppHorarioEntrenamientoController controller = new AppHorarioEntrenamientoController(servicio);

        when(servicio.obtenerActivosPorEquipo(2L, 10L)).thenReturn(List.of(new HorarioEntrenamientoResponse()));
        when(servicio.crear(anyLong(), any())).thenThrow(new SecurityException(MENSAJE));
        when(servicio.actualizar(anyLong(), anyLong(), any())).thenThrow(new SecurityException(MENSAJE));
        org.mockito.Mockito.doThrow(new SecurityException(MENSAJE)).when(servicio).eliminar(anyLong(), anyLong());

        assertThat(controller.obtenerPorEquipo(10L, usuario("2")).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<?> crear = controller.crear(new HorarioEntrenamientoCrearRequest(), usuario("2"));
        ResponseEntity<?> editar = controller.actualizar(20L, new HorarioEntrenamientoActualizarRequest(), usuario("2"));
        ResponseEntity<?> borrar = controller.eliminar(20L, usuario("2"));

        for (ResponseEntity<?> respuesta : List.of(crear, editar, borrar)) {
            assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(respuesta.getBody()).isEqualTo(MENSAJE);
        }
    }

    @Test
    void unCoordinadorOUnAdminCreaEditaYBorra() {
        HorarioEntrenamientoService servicio = mock(HorarioEntrenamientoService.class);
        AppHorarioEntrenamientoController controller = new AppHorarioEntrenamientoController(servicio);

        when(servicio.crear(anyLong(), any())).thenReturn(new HorarioEntrenamientoResponse());
        when(servicio.actualizar(anyLong(), anyLong(), any())).thenReturn(new HorarioEntrenamientoResponse());

        assertThat(controller.crear(new HorarioEntrenamientoCrearRequest(), usuario("1")).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(controller.actualizar(20L, new HorarioEntrenamientoActualizarRequest(), usuario("1")).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(controller.eliminar(20L, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
