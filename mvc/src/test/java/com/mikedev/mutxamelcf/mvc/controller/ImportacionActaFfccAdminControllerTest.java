package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.mikedev.mutxamelcf.model.ActaFfcv;
import com.mikedev.mutxamelcf.model.ActaFfcv.LadoActa;
import com.mikedev.mutxamelcf.model.ConfirmarActaRequest;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.Diferencias;
import com.mikedev.mutxamelcf.model.ResultadoImportacionActa;
import com.mikedev.mutxamelcf.service.ImportacionActaFfccService;

class ImportacionActaFfccAdminControllerTest {

    private static final LadoActa LADO = new LadoActa("Mutxamel C.F.", 1, List.of(), List.of(), List.of(), List.of());
    private static final ActaFfcv ACTA = new ActaFfcv(26474938L, "Primera FFCV", "Grup - 4", 13, "2026-12-13", "17:00",
            "Campo", true, false, LADO, LADO, List.of());
    private static final PrevisualizacionActa PREVIA = new PrevisualizacionActa(ACTA, null, List.of(), "VISITANTE",
            "Primer Equipo", "Teulada", "Teulada 1 - 6 Mutxamel", List.of(), List.of(), List.of(),
            new Diferencias(List.of(), List.of(), List.of(), List.of()), List.of(), List.of(), true);

    private ImportacionActaFfccService service;
    private ImportacionActaFfccAdminController controller;

    @BeforeEach
    void setUp() {
        service = mock(ImportacionActaFfccService.class);
        controller = new ImportacionActaFfccAdminController(service);
    }

    private static MockMultipartFile archivo(byte[] contenido) {
        return new MockMultipartFile("archivo", "acta.html", "text/html", contenido);
    }

    @Test
    void laVistaPreviaDevuelveLoDelServicioSinGuardarNada() {
        byte[] contenido = "<html></html>".getBytes();
        when(service.previsualizar(contenido)).thenReturn(PREVIA);

        ResponseEntity<?> respuesta = controller.previsualizar(archivo(contenido));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isSameAs(PREVIA);
        verify(service, never()).confirmar(any(), any());
    }

    @Test
    void rechazaUnArchivoVacioODemasiadoGrande() {
        assertThat(controller.previsualizar(archivo(new byte[0])).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        byte[] enorme = new byte[(int) ImportacionActaFfccAdminController.TAMANO_MAXIMO_BYTES + 1];

        assertThat(controller.previsualizar(archivo(enorme)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(service, never()).previsualizar(any(byte[].class));
    }

    @Test
    void unArchivoQueNoEsUnActaDaUn400ConSuMensaje() {
        when(service.previsualizar(any(byte[].class))).thenThrow(new IllegalArgumentException("No es un acta"));

        ResponseEntity<?> respuesta = controller.previsualizar(archivo("x".getBytes()));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(respuesta.getBody()).isEqualTo(Map.of("error", "No es un acta"));
    }

    @Test
    void elegirPartidoRehaceLaVistaPrevia() {
        when(service.previsualizar(ACTA, 50L)).thenReturn(PREVIA);

        ResponseEntity<?> respuesta = controller.elegirPartido(new ConfirmarActaRequest(ACTA, 50L, Map.of()));

        assertThat(respuesta.getBody()).isSameAs(PREVIA);
    }

    @Test
    void confirmarPasaElUsuarioDelPanelYDevuelveElResultado() {
        ConfirmarActaRequest request = new ConfirmarActaRequest(ACTA, 50L, Map.of("5", 100L));
        ResultadoImportacionActa resultado = new ResultadoImportacionActa(50L, "6-1", 3, 27, 17, 10, 16, List.of());
        when(service.confirmar("admin", request)).thenReturn(resultado);

        ResponseEntity<?> respuesta = controller.confirmar(request,
                new UsernamePasswordAuthenticationToken("admin", "x"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isSameAs(resultado);
    }

    @Test
    void confirmarTraduceLosErroresDeDatosAUn400ConSuMensaje() {
        when(service.confirmar(eq("admin"), any())).thenThrow(new IllegalArgumentException("Faltan jugadores"));

        ResponseEntity<?> respuesta = controller.confirmar(new ConfirmarActaRequest(ACTA, 50L, Map.of()),
                new UsernamePasswordAuthenticationToken("admin", "x"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(respuesta.getBody()).isEqualTo(Map.of("error", "Faltan jugadores"));
    }

    @Test
    void confirmarSinActaEsUn400() {
        ResponseEntity<?> respuesta = controller.confirmar(new ConfirmarActaRequest(null, null, null), null);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(service, never()).confirmar(any(), any());
    }

    @Test
    void unErrorInesperadoEsUn500SinDetalles() {
        when(service.confirmar(any(), any())).thenThrow(new IllegalStateException("secreto interno"));

        ResponseEntity<?> respuesta = controller.confirmar(new ConfirmarActaRequest(ACTA, 50L, Map.of()), null);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(respuesta.getBody().toString()).doesNotContain("secreto");
    }
}
