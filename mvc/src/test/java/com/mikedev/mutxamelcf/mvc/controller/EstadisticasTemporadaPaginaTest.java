package com.mikedev.mutxamelcf.mvc.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.CuerpoTecnicoDTO;
import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.JugadorFila;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Lideres;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Racha;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Resumen;
import com.mikedev.mutxamelcf.model.JugadorDTO;
import com.mikedev.mutxamelcf.service.CuerpoTecnicoService;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;
import com.mikedev.mutxamelcf.service.JugadorService;

/** La sección "Estadísticas de la temporada" de /categorias/{equipo}, con la plantilla real. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EstadisticasTemporadaPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @MockBean
    private JugadorService jugadorService;

    @MockBean
    private CuerpoTecnicoService cuerpoTecnicoService;

    @MockBean
    private EstadisticasPublicasService estadisticasPublicasService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        reset(jugadorService, cuerpoTecnicoService, estadisticasPublicasService);
        when(jugadorService.plantillaEnPreparacion("Primer Equipo")).thenReturn(false);
        when(jugadorService.plantillaEnPreparacion("Alevín B")).thenReturn(false);
        when(jugadorService.obtenerJugadoresPorEquipo("Primer Equipo")).thenReturn(List.of(new JugadorDTO()));
        when(jugadorService.obtenerJugadoresPorEquipo("Alevín B")).thenReturn(List.of(new JugadorDTO()));
        when(cuerpoTecnicoService.obtenerCuerpoTecnicoPorEquipo("Primer Equipo")).thenReturn(List.<CuerpoTecnicoDTO>of());
        when(cuerpoTecnicoService.obtenerCuerpoTecnicoPorEquipo("Alevín B")).thenReturn(List.<CuerpoTecnicoDTO>of());
        when(estadisticasPublicasService.equipos()).thenReturn(List.of(new EquipoEstadisticasPublicasDTO(21L, "Primer Equipo")));
    }

    private static JugadorFila jugador(long id, String nombre, int dorsal, int minutos, int goles, int amarillas,
            int rojas, boolean menor) {
        return new JugadorFila(id, nombre, dorsal, "Delantero", null, menor, false, 10, 8, 2, 9, minutos, goles,
                amarillas, rojas);
    }

    private void estadisticas(boolean minutosCompletos) {
        JugadorFila aguiar = jugador(1, "Aguiar", 9, 1080, 5, 1, 0, false);
        JugadorFila carbonell = jugador(2, "Juan Carbonell", 10, 987, 9, 2, 1, false);
        JugadorFila juvenil = jugador(3, "Juvenil Menor", 30, 20, 1, 0, 0, true);

        EstadisticasTemporadaEquipoDTO dto = new EstadisticasTemporadaEquipoDTO(
                new Resumen(2, 1, 1, 0, 5, 2, 3, 22),
                List.of(new Racha(1L, 1, "Pego C.F.", "3-1", 3, 1, true, "G", "LIGA"),
                        new Racha(2L, 2, "Alcoy", "2-2", 2, 2, false, "E", "LIGA")),
                new Lideres(List.of(carbonell, aguiar, juvenil), minutosCompletos ? List.of(aguiar, carbonell) : List.of(),
                        List.of(carbonell, aguiar)),
                List.of(aguiar, carbonell, juvenil), minutosCompletos);

        when(estadisticasPublicasService.estadisticasEquipo(21L)).thenReturn(dto);
    }

    @Test
    void laPaginaDelPrimerEquipoMuestraLaSeccionDeEstadisticas() throws Exception {
        estadisticas(true);

        mockMvc.perform(get("/categorias/Primer Equipo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"estadisticas-temporada\"")))
                .andExpect(content().string(containsString("Estadísticas de la temporada")))
                // Racha con el resultado y el rival en el title.
                .andExpect(content().string(containsString("title=\"3-1 · Pego C.F.\"")))
                // Líderes y tabla.
                .andExpect(content().string(containsString("Minutos")))
                .andExpect(content().string(containsString("Juan Carbonell")))
                .andExpect(content().string(containsString("id=\"est-tabla\"")))
                .andExpect(content().string(not(containsString("no se muestran"))));
    }

    @Test
    void sinMinutosCompletosNoHayLiderDeMinutosLaColumnaPonemosGuionYSaleLaNota() throws Exception {
        estadisticas(false);

        mockMvc.perform(get("/categorias/Primer Equipo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"estadisticas-temporada\"")))
                .andExpect(content().string(not(containsString("<h4>Minutos</h4>"))))
                .andExpect(content().string(containsString("Los minutos no se muestran")));
    }

    @Test
    void unJugadorInvitadoSaleSinEtiquetaEnNingunSitio() throws Exception {
        JugadorFila invitado = new JugadorFila(4L, "Prestado Filial", 21, "Medio", null, false, true, 5, 4, 1, 5, 400, 3, 0, 0);
        EstadisticasTemporadaEquipoDTO dto = new EstadisticasTemporadaEquipoDTO(
                new Resumen(1, 1, 0, 0, 3, 0, 3, 1), List.of(),
                new Lideres(List.of(invitado), List.of(invitado), List.of()), List.of(invitado), true);
        when(estadisticasPublicasService.estadisticasEquipo(21L)).thenReturn(dto);

        for (String idioma : List.of("es", "ca", "en")) {
            mockMvc.perform(get("/categorias/Primer Equipo").param("lang", idioma).header("Accept-Language", idioma))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Prestado Filial")))
                    .andExpect(content().string(not(containsString("nvitado"))))
                    .andExpect(content().string(not(containsString("onvidat"))))
                    .andExpect(content().string(not(containsString("(guest)"))))
                    .andExpect(content().string(not(containsString("(filial)"))));
        }
    }

    @Test
    void siElCalculoFallaLaPaginaSeMuestraIgualSinLaSeccion() throws Exception {
        when(estadisticasPublicasService.estadisticasEquipo(21L)).thenThrow(new IllegalStateException("dato raro"));

        mockMvc.perform(get("/categorias/Primer Equipo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cuerpo Técnico")))
                .andExpect(content().string(not(containsString("estadisticas-temporada"))))
                .andExpect(content().string(not(containsString("Estadísticas de la temporada"))));
    }

    @Test
    void laPaginaDeUnEquipoDeLaCanteraNoTieneLaSeccion() throws Exception {
        mockMvc.perform(get("/categorias/Alevín B"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("estadisticas-temporada"))))
                .andExpect(content().string(not(containsString("Estadísticas de la temporada"))));
    }
}
