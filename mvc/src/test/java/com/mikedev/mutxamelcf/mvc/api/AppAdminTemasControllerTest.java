package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemasAppResponse;
import com.mikedev.mutxamelcf.service.TemaAppService;

/** /api/app/admin/temas: solo ADMIN_APP, también en la lectura. */
class AppAdminTemasControllerTest {

    private TemaAppService servicio;
    private AppAdminTemasController controller;

    private static Authentication usuario(String id) {
        return new UsuarioAuth(id);
    }

    private static final class UsuarioAuth extends UsernamePasswordAuthenticationToken {
        UsuarioAuth(String id) {
            super(id, "x", List.of());
        }
    }

    private static TemaAppResponse navidad() {
        return new TemaAppResponse(7L, "Navidad", "NAVIDAD", "Navidad", LocalDate.of(2026, 12, 22),
                LocalDate.of(2027, 1, 6), 16, "ACTIVO", false, true);
    }

    @BeforeEach
    void setUp() {
        servicio = mock(TemaAppService.class);
        controller = new AppAdminTemasController(servicio);
        when(servicio.puedeGestionar(1L)).thenReturn(true);
    }

    @Test
    void sinSesionEs401() {
        assertThat(controller.listar(null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(controller.listar(usuario("no-numero")).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unEntrenadorOUnCoordinadorRecibe403EnTodoSinTocarNada() {
        // 2 no es ADMIN_APP
        assertThat(controller.listar(usuario("2")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.crear(new TemaAppRequest(), usuario("2")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.actualizar(7L, new TemaAppRequest(), usuario("2")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.eliminar(7L, usuario("2")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        verify(servicio, never()).listar();
        verify(servicio, never()).crear(any(), any(), any());
        verify(servicio, never()).eliminar(any(), any(), any());
    }

    @Test
    void elAdminAppListaConElTemaDeHoy() {
        TemasAppResponse respuesta = new TemasAppResponse(List.of(navidad()), null);
        when(servicio.listar()).thenReturn(respuesta);

        ResponseEntity<?> r = controller.listar(usuario("1"));

        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).isEqualTo(respuesta);
    }

    @Test
    void crearEs201EditarEs200YBorrarEs204() {
        TemaAppRequest request = new TemaAppRequest();
        when(servicio.crear(1L, null, request)).thenReturn(navidad());
        when(servicio.actualizar(1L, null, 7L, request)).thenReturn(navidad());

        assertThat(controller.crear(request, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.actualizar(7L, request, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.eliminar(7L, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(servicio).eliminar(eq(1L), eq(null), eq(7L));
    }

    @Test
    void unaValidacionFallidaEs400ConElMotivo() {
        when(servicio.crear(eq(1L), any(), any())).thenThrow(new IllegalArgumentException("El nombre es obligatorio"));

        ResponseEntity<?> r = controller.crear(new TemaAppRequest(), usuario("1"));

        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(r.getBody()).isEqualTo("El nombre es obligatorio");
    }

    @Test
    void unFalloInesperadoEs500() {
        doThrow(new IllegalStateException("base de datos")).when(servicio).eliminar(any(), any(), any());

        assertThat(controller.eliminar(7L, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
