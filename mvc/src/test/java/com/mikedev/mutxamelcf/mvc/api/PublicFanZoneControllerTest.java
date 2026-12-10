package com.mikedev.mutxamelcf.mvc.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** GET /api/public/fanzone/cancion con ficheros de prueba (no el .mp3 real del club). */
class PublicFanZoneControllerTest {

    private static final String AUDIO = "classpath:fanzone/cancion-prueba.mp3";
    private static final String LETRA = "classpath:fanzone/letra-prueba.txt";
    private static final String SPOTIFY = "https://open.spotify.com/track/abc";
    private static final String YOUTUBE = "https://youtu.be/xyz";

    private static MockMvc mvc(String titulo, String autor, String spotify, String youtube, String audio,
            String letra) {
        PublicFanZoneController controller = new PublicFanZoneController(new DefaultResourceLoader(), titulo, autor,
                spotify, youtube, audio, letra);

        controller.cargar();

        return MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter())
                .build();
    }

    @Test
    void conAudioYLetraDevuelveTodoYCacheaCincoMinutos() throws Exception {
        mvc("Himno", "Peña", SPOTIFY, YOUTUBE, AUDIO, LETRA).perform(get("/api/public/fanzone/cancion"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(jsonPath("$.titulo").value("Himno"))
                .andExpect(jsonPath("$.autor").value("Peña"))
                .andExpect(jsonPath("$.audioUrl").value(matchesPattern("/media/cancion-club\\.mp3\\?v=[0-9a-f]{10}")))
                .andExpect(jsonPath("$.spotifyUrl").value(SPOTIFY))
                .andExpect(jsonPath("$.youtubeUrl").value(YOUTUBE))
                // Sin la marca de orden de bytes, con las líneas en blanco entre estrofas y la tilde intacta
                .andExpect(jsonPath("$.letra").value("Primera estrofa\nlinea dos\n\nSegunda estrofa con tilde: canción"))
                // No se saca la duración del MP3 (haría falta una librería nueva)
                .andExpect(jsonPath("$.duracionSegundos").doesNotExist());
    }

    @Test
    void laVersionCambiaSoloSiCambiaElAudio() throws Exception {
        String uno = mvc("T", "", "", "", AUDIO, LETRA).perform(get("/api/public/fanzone/cancion")).andReturn()
                .getResponse().getContentAsString();
        String otraVez = mvc("T", "", "", "", AUDIO, LETRA).perform(get("/api/public/fanzone/cancion")).andReturn()
                .getResponse().getContentAsString();
        String otroAudio = mvc("T", "", "", "", "classpath:static/media/prueba.mp3", LETRA)
                .perform(get("/api/public/fanzone/cancion")).andReturn().getResponse().getContentAsString();

        org.junit.jupiter.api.Assertions.assertEquals(uno, otraVez);
        org.junit.jupiter.api.Assertions.assertNotEquals(uno, otroAudio);
    }

    @Test
    void sinFicheroDeLetraONoVieneLaLetra() throws Exception {
        mvc("Himno", "Peña", SPOTIFY, YOUTUBE, AUDIO, "classpath:fanzone/no-existe.txt")
                .perform(get("/api/public/fanzone/cancion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Himno"))
                .andExpect(jsonPath("$.letra").doesNotExist());
    }

    @Test
    void conLaLetraVaciaTampocoViene() throws Exception {
        mvc("Himno", "Peña", SPOTIFY, YOUTUBE, AUDIO, "classpath:fanzone/letra-vacia.txt")
                .perform(get("/api/public/fanzone/cancion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.letra").doesNotExist());
    }

    @Test
    void sinAudioResponde404() throws Exception {
        mvc("Himno", "Peña", SPOTIFY, YOUTUBE, "classpath:fanzone/no-existe.mp3", LETRA)
                .perform(get("/api/public/fanzone/cancion"))
                .andExpect(status().isNotFound());
    }

    @Test
    void elAutorSpotifyOYoutubeVaciosOEnBlancoNoSeEnvian() throws Exception {
        mvc("Himno", "", "  ", "", AUDIO, LETRA).perform(get("/api/public/fanzone/cancion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autor").doesNotExist())
                .andExpect(jsonPath("$.spotifyUrl").doesNotExist())
                .andExpect(jsonPath("$.youtubeUrl").doesNotExist());

        // Solo falta uno: los demás sí se envían.
        mvc("Himno", "Peña", SPOTIFY, "", AUDIO, LETRA).perform(get("/api/public/fanzone/cancion"))
                .andExpect(jsonPath("$.autor").value("Peña"))
                .andExpect(jsonPath("$.spotifyUrl").value(SPOTIFY))
                .andExpect(jsonPath("$.youtubeUrl").doesNotExist());
    }
}
