package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class SubidaDemasiadoGrandeAdviceTest {

    private final SubidaDemasiadoGrandeAdvice advice = new SubidaDemasiadoGrandeAdvice();

    private Object responder(MockHttpServletRequest peticion) {
        return advice.demasiadoGrande(peticion, new MaxUploadSizeExceededException(8L * 1024 * 1024),
                new RedirectAttributesModelMap());
    }

    private static MockHttpServletRequest post(String uri) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", uri);
        r.setRequestURI(uri);
        return r;
    }

    @Test
    void ajaxEnJugadoresResponde413ConJsonYElMaximoDeLaPantalla() {
        MockHttpServletRequest r = post("/admin/jugadores/guardar");
        r.addHeader("X-CSRF-TOKEN", "t");

        ResponseEntity<?> respuesta = (ResponseEntity<?>) responder(r);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(respuesta.getBody()).hasToString("{error=La imagen pesa demasiado (máximo 5 MB).}");
    }

    @Test
    void ajaxEnNoticiasUsaSuMaximoYEnOtraPantallaElDeMaxFileSize() {
        MockHttpServletRequest noticias = post("/admin/noticias/guardar");
        noticias.addHeader("X-Requested-With", "XMLHttpRequest");
        MockHttpServletRequest otra = post("/admin/lo-que-sea");
        otra.addHeader("Accept", "application/json");

        assertThat(((ResponseEntity<?>) responder(noticias)).getBody())
                .hasToString("{error=La imagen pesa demasiado (máximo 2 MB).}");
        assertThat(((ResponseEntity<?>) responder(otra)).getBody())
                .hasToString("{error=La imagen pesa demasiado (máximo 8 MB).}");
    }

    @Test
    void sinAjaxSigueElCuatrocientosTreceVacio() {
        ResponseEntity<?> respuesta = (ResponseEntity<?>) responder(post("/admin/jugadores/guardar"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(respuesta.getBody()).isNull();
    }

    @Test
    void fondosDeCartelesSigueConSuRedireccion() {
        MockHttpServletRequest r = post("/admin/fondos-carteles/subir");
        r.addHeader("X-Requested-With", "XMLHttpRequest");

        assertThat(responder(r)).isEqualTo("redirect:/admin/fondos-carteles");
    }
}
