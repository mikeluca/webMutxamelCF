package com.mikedev.mutxamelcf.mvc.api;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
 * /media/** sin sesión, con la plantilla de seguridad real. Usa un fichero de prueba (src/test/resources/static/media/prueba.mp3,
 * 4096 bytes), no el .mp3 del club. El reproductor de iOS necesita los rangos de bytes (206) para empezar a sonar y saltar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MediaEstaticosTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sinSesionSeServeElAudioConSuTipoYElCachePublicoDeUnDia() throws Exception {
        mockMvc.perform(get("/media/prueba.mp3"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/mpeg"))
                .andExpect(header().string("Accept-Ranges", "bytes"))
                .andExpect(header().string("Content-Length", "4096"))
                .andExpect(header().string("Cache-Control", containsString("max-age=86400")))
                .andExpect(header().string("Cache-Control", containsString("public")));
    }

    @Test
    void conRangeResponde206ConElTrozoPedido() throws Exception {
        mockMvc.perform(get("/media/prueba.mp3").header("Range", "bytes=100-199"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Content-Type", "audio/mpeg"))
                .andExpect(header().string("Accept-Ranges", "bytes"))
                .andExpect(header().string("Content-Range", "bytes 100-199/4096"))
                .andExpect(header().string("Content-Length", "100"));
    }

    @Test
    void conRangeAbiertoPorElFinalTambienResponde206() throws Exception {
        mockMvc.perform(get("/media/prueba.mp3").header("Range", "bytes=4000-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Content-Range", "bytes 4000-4095/4096"));
    }

    @Test
    void unFicheroQueNoExisteDa404SinPedirSesion() throws Exception {
        mockMvc.perform(get("/media/no-existe.mp3")).andExpect(status().isNotFound());
    }

    @Test
    void laCancionSinAudioEnElProyectoDa404YNoPideSesion() throws Exception {
        // En los tests no hay static/media/cancion-club.mp3: la API responde 404 (no 401 ni 403)
        mockMvc.perform(get("/api/public/fanzone/cancion")).andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }
}
