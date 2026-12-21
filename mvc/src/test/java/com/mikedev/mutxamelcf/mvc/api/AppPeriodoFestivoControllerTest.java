package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.ResumenFestivo;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;

/** /api/app/periodos-festivos y /api/app/categorias-edad: solo coordinadores y ADMIN_APP gestionan; el resumen vuelve en la respuesta. */
class AppPeriodoFestivoControllerTest {

    private PeriodoFestivoService servicio;
    private AppPeriodoFestivoController controller;

    private static Authentication usuario(String id) {
        Authentication auth = new TestingAuthenticationToken(id, null);
        auth.setAuthenticated(true);
        return auth;
    }

    @BeforeEach
    void setUp() {
        servicio = mock(PeriodoFestivoService.class);
        controller = new AppPeriodoFestivoController(servicio);
        when(servicio.puedeGestionar(1L)).thenReturn(true);
        when(servicio.puedeGestionar(2L)).thenReturn(false);
    }

    private static PeriodoFestivoResponse navidad() {
        return new PeriodoFestivoResponse(7L, 5L, "Navidad", LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6), 16,
                true, List.of());
    }

    @Test
    void sinSesionDa401() {
        assertThat(controller.listar(null, false, null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(controller.crear(new PeriodoFestivoRequest(), null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unEntrenadorOUnaFamiliaRecibe403EnTodo() {
        assertThat(controller.listar(null, false, usuario("2")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        org.mockito.Mockito.doThrow(new SecurityException("Solo los coordinadores pueden gestionar los periodos festivos"))
                .when(servicio).crear(eq(2L), any(), any());
        org.mockito.Mockito.doThrow(new SecurityException("no")).when(servicio).actualizar(eq(2L), any(), any(), any());
        org.mockito.Mockito.doThrow(new SecurityException("no")).when(servicio).eliminar(eq(2L), any(), any());

        ResponseEntity<?> crear = controller.crear(new PeriodoFestivoRequest(), usuario("2"));

        assertThat(crear.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(crear.getBody()).isEqualTo("Solo los coordinadores pueden gestionar los periodos festivos");
        assertThat(controller.actualizar(7L, new PeriodoFestivoRequest(), usuario("2")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.eliminar(7L, usuario("2")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(servicio, never()).listar(any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void elCoordinadorListaLosDeLaTemporada() {
        when(servicio.listar(5L, false)).thenReturn(List.of(navidad()));

        ResponseEntity<?> respuesta = controller.listar(5L, false, usuario("1"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isEqualTo(List.of(navidad()));
    }

    @Test
    void sinElParametroNoSalenLosSoloTemaYConIncluirSoloTemaTrueSi() {
        PeriodoFestivoResponse soloTema = new PeriodoFestivoResponse(9L, 5L, "Cáncer de mama", LocalDate.of(2026, 10, 19),
                LocalDate.of(2026, 10, 19), 1, true, List.of(), "CANCER_MAMA", true);

        when(servicio.listar(5L, false)).thenReturn(List.of(navidad()));
        when(servicio.listar(5L, true)).thenReturn(List.of(navidad(), soloTema));

        assertThat(controller.listar(5L, false, usuario("1")).getBody()).isEqualTo(List.of(navidad()));

        ResponseEntity<?> con = controller.listar(5L, true, usuario("1"));

        assertThat(con.getBody()).isEqualTo(List.of(navidad(), soloTema));
        assertThat(((List<PeriodoFestivoResponse>) con.getBody()).get(1).soloTema()).isTrue();
        assertThat(((List<PeriodoFestivoResponse>) con.getBody()).get(1).temaArranque()).isEqualTo("CANCER_MAMA");
    }

    @Test
    void crearEditarYBorrarDevuelvenElResumenDeLaOperacion() {
        PeriodoFestivoRequest request = new PeriodoFestivoRequest();
        ResumenFestivo resumen = new ResumenFestivo(34, 2, 5, 0);

        when(servicio.crear(1L, null, request)).thenReturn(new PeriodoFestivoOperacionResponse(navidad(), resumen));
        when(servicio.actualizar(1L, null, 7L, request))
                .thenReturn(new PeriodoFestivoOperacionResponse(navidad(), resumen));
        when(servicio.eliminar(1L, null, 7L))
                .thenReturn(new PeriodoFestivoOperacionResponse(null, new ResumenFestivo(0, 0, 0, 18)));

        ResponseEntity<?> creado = controller.crear(request, usuario("1"));

        assertThat(creado.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(((PeriodoFestivoOperacionResponse) creado.getBody()).resumen()).isEqualTo(resumen);

        assertThat(controller.actualizar(7L, request, usuario("1")).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<?> borrado = controller.eliminar(7L, usuario("1"));

        assertThat(borrado.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((PeriodoFestivoOperacionResponse) borrado.getBody()).resumen().sesionesRegeneradas()).isEqualTo(18);
    }

    @Test
    void unaValidacionFallidaDa400ConElMensajeDelServidor() {
        when(servicio.crear(eq(1L), any(), any()))
                .thenThrow(new IllegalArgumentException("Un periodo festivo no puede durar más de 90 días"));

        ResponseEntity<?> respuesta = controller.crear(new PeriodoFestivoRequest(), usuario("1"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(respuesta.getBody()).isEqualTo("Un periodo festivo no puede durar más de 90 días");
    }

    @Test
    void lasCategoriasVanEnElOrdenDelClub() {
        when(servicio.categorias()).thenReturn(List.of("Benjamín", "Alevín", "Infantil"));

        ResponseEntity<?> respuesta = controller.categorias(usuario("2"));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isEqualTo(List.of("Benjamín", "Alevín", "Infantil"));
    }
}
