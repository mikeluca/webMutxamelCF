package com.mikedev.mutxamelcf.mvc.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.ResultadoImportacionActa;
import com.mikedev.mutxamelcf.service.ImportacionActaFfccService;

/** Seguridad real de "Importar acta FFCV": los mismos permisos que el importador de partidos (SUPER y ADMIN, con CSRF). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ImportacionActaFfccSeguridadTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @MockBean
    private ImportacionActaFfccService service;

    @Autowired
    private MockMvc mockMvc;

    private static final String JSON = """
            {"acta":{"codacta":1,"competicion":"","grupo":"","jornada":1,"fecha":"2026-12-13","hora":"17:00",
             "campo":"","cerrada":true,"suspendido":false,
             "local":{"equipo":"A","goles":0,"jugadores":[],"goleadores":[],"cambios":[],"tarjetas":[]},
             "visitante":{"equipo":"Mutxamel","goles":0,"jugadores":[],"goleadores":[],"cambios":[],"tarjetas":[]},
             "avisos":[]},"partidoId":50,"jugadores":{"7":null,"8":100}}
            """;

    private static MockMultipartFile html() {
        return new MockMultipartFile("archivo", "acta.html", "text/html", "<html></html>".getBytes());
    }

    @Test
    void elEntrenadorRecibe403EnTodasLasRutas() throws Exception {
        mockMvc.perform(multipart("/admin/ffcv/acta/previsualizar").file(html()).with(csrf())
                .with(user("entrenador").roles("ENTRENADOR"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/ffcv/acta/partido").with(csrf()).with(user("entrenador").roles("ENTRENADOR"))
                .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/ffcv/acta/confirmar").with(csrf()).with(user("entrenador").roles("ENTRENADOR"))
                .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isForbidden());

        verify(service, never()).previsualizar(any(byte[].class));
        verify(service, never()).confirmar(any(), any());
    }

    @Test
    void sinCsrfNoSeConfirma() throws Exception {
        mockMvc.perform(post("/admin/ffcv/acta/confirmar").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isForbidden());

        verify(service, never()).confirmar(any(), any());
    }

    @Test
    void elAdminPrevisualizaYConfirma() throws Exception {
        when(service.confirmar(any(), any())).thenReturn(
                new ResultadoImportacionActa(50L, "6-1", 0, 27, 17, 10, 16, List.of()));

        mockMvc.perform(post("/admin/ffcv/acta/confirmar").with(csrf()).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("6-1")).andExpect(jsonPath("$.eventosCreados").value(27));

        mockMvc.perform(multipart("/admin/ffcv/acta/previsualizar").file(html()).with(csrf())
                .with(user("super").roles("SUPER"))).andExpect(status().isOk());
    }
}
