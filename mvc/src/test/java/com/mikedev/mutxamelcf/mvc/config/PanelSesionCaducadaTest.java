package com.mikedev.mutxamelcf.mvc.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;

/**
 * Qué responde el panel a un 403 cuando lo pide el JavaScript (fetch): un JSON con un texto que el modal puede enseñar,
 * con la seguridad real. Las peticiones normales se quedan con el 403 de siempre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PanelSesionCaducadaTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void guardarJugadorAjaxSinTokenCsrfDaSesionCaducada() throws Exception {
        mockMvc.perform(multipart("/admin/jugadores/guardar")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .with(user("u").roles("SUPER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.sesionCaducada").value(true))
                .andExpect(jsonPath("$.error").value(containsString("Recarga la página (F5)")));
    }

    @Test
    void guardarJugadorAjaxConTokenCsrfNoValidoDaSesionCaducada() throws Exception {
        mockMvc.perform(multipart("/admin/jugadores/guardar")
                        .header("X-CSRF-TOKEN", "token-viejo")
                        .with(user("u").roles("SUPER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.sesionCaducada").value(true));
    }

    @Test
    void guardarJugadorAjaxSinPermisoDaNoTienesPermiso() throws Exception {
        mockMvc.perform(multipart("/admin/jugadores/guardar")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .with(csrf())
                        .with(user("u").roles("OFICINA")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("No tienes permiso para hacer esto."))
                .andExpect(jsonPath("$.sesionCaducada").doesNotExist());
    }

    @Test
    void sinAjaxElForbiddenSigueSiendoElDeSiempre() throws Exception {
        mockMvc.perform(post("/admin/jugadores/guardar").with(user("u").roles("SUPER")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }
}
