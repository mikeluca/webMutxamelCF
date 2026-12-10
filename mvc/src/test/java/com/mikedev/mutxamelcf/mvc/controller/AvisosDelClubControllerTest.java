package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.ReporteComunicacionRequest;
import com.mikedev.mutxamelcf.mvc.communication.ComunicacionesService;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.ModeracionService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

/** Los avisos firmados por el club (sin autor): cómo los devuelve el detalle y que no se pueden reportar. */
class AvisosDelClubControllerTest {

    private static Authentication usuario(String id) {
        Authentication auth = new TestingAuthenticationToken(id, null);
        auth.setAuthenticated(true);
        return auth;
    }

    private static Comunicacion avisoDelClub() {
        Comunicacion aviso = new Comunicacion();
        aviso.setId(50L);
        aviso.setTitulo("Sin entrenamiento");
        aviso.setContenido("Alevín A: no hay entrenamiento el 08/12 (Inmaculada).");
        aviso.setUsuarioAutorId(null);
        aviso.setTipo("PRIVADA");
        return aviso;
    }

    @Test
    void elDetalleDeUnAvisoDelClubLlevaMutxamelCfRolClubAutorCeroYDelClub() {
        ComunicacionService service = mock(ComunicacionService.class);
        AppComunicacionController controller = new AppComunicacionController(service);

        when(service.obtenerPorId(50L, 5L)).thenReturn(avisoDelClub());

        ResponseEntity<?> respuesta = controller.obtenerPorId(50L, usuario("5"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);

        @SuppressWarnings("unchecked")
        Map<String, Object> cuerpo = (Map<String, Object>) respuesta.getBody();

        assertThat(cuerpo).containsEntry("id", 50L).containsEntry("usuarioAutorId", 0L)
                .containsEntry("autorNombre", "Mutxamel CF").containsEntry("autorRol", "CLUB")
                .containsEntry("delClub", true).containsEntry("titulo", "Sin entrenamiento");
    }

    @Test
    void elDetalleDeUnaComunicacionNormalSigueSiendoLaDeSiempre() {
        ComunicacionService service = mock(ComunicacionService.class);
        AppComunicacionController controller = new AppComunicacionController(service);

        Comunicacion normal = avisoDelClub();
        normal.setUsuarioAutorId(9L);

        when(service.obtenerPorId(51L, 5L)).thenReturn(normal);

        assertThat(controller.obtenerPorId(51L, usuario("5")).getBody()).isSameAs(normal);
    }

    @Test
    void reportarUnAvisoDelClubDa400ConSuMensajeYNoRegistraNada() {
        ComunicacionService comunicacionService = mock(ComunicacionService.class);
        UsuarioAppService usuarioAppService = mock(UsuarioAppService.class);
        ModeracionService moderacionService = mock(ModeracionService.class);
        AppReporteComunicacionController controller = new AppReporteComunicacionController(comunicacionService,
                usuarioAppService, mock(ComunicacionesService.class), moderacionService);

        when(comunicacionService.obtenerPorId(50L, 5L)).thenReturn(avisoDelClub());

        ReporteComunicacionRequest request = new ReporteComunicacionRequest();
        request.setMotivo("spam");

        ResponseEntity<?> respuesta = controller.reportar(50L, request, usuario("5"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(respuesta.getBody()).isEqualTo("Los avisos del club no se pueden reportar");
        verify(moderacionService, never()).registrarReporte(any(), any(), any());
    }
}
