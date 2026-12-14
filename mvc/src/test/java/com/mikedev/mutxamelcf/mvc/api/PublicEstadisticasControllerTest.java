package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;

/**
 * El servicio devuelve null cuando no hay estadísticas públicas (equipo fuera de estadisticas.publicas.equipos, jugador
 * de la cantera o juvenil menor invitado: lo comprueba EstadisticasPublicasServiceImplH2Test); aquí, que eso es un 404 y
 * que lo demás lleva Cache-Control público de 5 minutos.
 */
class PublicEstadisticasControllerTest {

    private final EstadisticasPublicasService servicio = mock(EstadisticasPublicasService.class);
    private final PublicEstadisticasController controller = new PublicEstadisticasController(servicio);

    private static final String CACHE = "max-age=300, public";

    @Test
    void listaLosEquiposConEstadisticasPublicasConCachePublica() {
        when(servicio.equipos()).thenReturn(List.of(new EquipoEstadisticasPublicasDTO(21L, "Primer Equipo")));

        ResponseEntity<List<EquipoEstadisticasPublicasDTO>> respuesta = controller.equipos();

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).extracting("nombre").containsExactly("Primer Equipo");
        assertThat(respuesta.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo(CACHE);
    }

    @Test
    void devuelveLasEstadisticasDelEquipoConCachePublica() {
        EstadisticasTemporadaEquipoDTO dto = new EstadisticasTemporadaEquipoDTO(
                new EstadisticasTemporadaEquipoDTO.Resumen(1, 1, 0, 0, 2, 0, 3, 10), List.of(),
                new EstadisticasTemporadaEquipoDTO.Lideres(List.of(), List.of(), List.of()), List.of(), true);
        when(servicio.estadisticasEquipo(21L)).thenReturn(dto);

        ResponseEntity<EstadisticasTemporadaEquipoDTO> respuesta = controller.equipo(21L);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isEqualTo(dto);
        assertThat(respuesta.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo(CACHE);
    }

    @Test
    void unEquipoSinEstadisticasPublicasEs404() {
        when(servicio.estadisticasEquipo(5L)).thenReturn(null);

        assertThat(controller.equipo(5L).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void devuelveLaFichaDelJugadorConCachePublica() {
        EstadisticasTemporadaJugadorDTO dto = new EstadisticasTemporadaJugadorDTO(
                new EstadisticasTemporadaJugadorDTO.Cabecera(1L, "Aguiar", "Antonio Aguiar", 9, "Delantero", 21L, "Primer Equipo", null,
                        false),
                new EstadisticasTemporadaJugadorDTO.Totales(1, 1, 0, 1, 90, 2, 0, 0, true), List.of());
        when(servicio.estadisticasJugador(1L)).thenReturn(dto);

        ResponseEntity<EstadisticasTemporadaJugadorDTO> respuesta = controller.jugador(1L);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).isEqualTo(dto);
        assertThat(respuesta.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo(CACHE);
    }

    @Test
    void unJugadorDeLaCanteraOUnJuvenilMenorInvitadoEs404() {
        when(servicio.estadisticasJugador(100L)).thenReturn(null); // cantera
        when(servicio.estadisticasJugador(9L)).thenReturn(null); // menor invitado

        assertThat(controller.jugador(100L).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller.jugador(9L).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
