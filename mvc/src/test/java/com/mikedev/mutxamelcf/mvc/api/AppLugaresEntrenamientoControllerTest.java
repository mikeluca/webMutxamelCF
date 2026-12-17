package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class AppLugaresEntrenamientoControllerTest {

    private final AppLugaresEntrenamientoController controller = new AppLugaresEntrenamientoController();

    @Test
    void sinSesionEs401() {
        assertThat(controller.obtener(null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void conSesionDevuelveLasTresOpcionesEnOrden() {
        ResponseEntity<?> r = controller.obtener(new UsernamePasswordAuthenticationToken("1", "x", java.util.List.of()));

        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Map<?, ?>) r.getBody()).get("predefinidos")).isEqualTo(java.util.List.of(
                "Polideportivo Mutxamel \"Els Oms\" Fútbol",
                "Polideportivo Mutxamel \"Els Oms\" Fútbol Sala",
                "Hogar Provincial de Alicante"));
    }
    @Test
    void tambienDevuelveLosLugaresConZonasYLasTresZonas() {
        ResponseEntity<?> r = controller.obtener(new UsernamePasswordAuthenticationToken("1", "x", java.util.List.of()));
        Map<?, ?> cuerpo = (Map<?, ?>) r.getBody();

        assertThat(cuerpo.get("conZonas")).isEqualTo(java.util.List.of("Polideportivo Mutxamel \"Els Oms\" Fútbol"));
        assertThat(cuerpo.get("zonas")).isEqualTo(java.util.List.of(
                Map.of("codigo", "CAMPO_ENTERO", "nombre", "Campo entero"),
                Map.of("codigo", "MITAD_1", "nombre", "Mitad 1"),
                Map.of("codigo", "MITAD_2", "nombre", "Mitad 2")));
    }
}
