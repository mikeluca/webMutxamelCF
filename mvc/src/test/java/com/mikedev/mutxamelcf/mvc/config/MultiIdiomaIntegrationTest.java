package com.mikedev.mutxamelcf.mvc.config;

import com.google.firebase.FirebaseApp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprueba que la infraestructura de multi-idioma (es/ca/en) funciona de
 * verdad de punta a punta: cada pagina publica se renderiza sin errores
 * en castellano, valenciano e ingles (lo que ademas detecta cualquier
 * clave de messages.properties/messages_ca.properties/messages_en.properties
 * mal escrita o inexistente, ya que Thymeleaf lanza excepcion si falta una
 * clave #{...} usada en la plantilla), y que ?lang=ca / ?lang=en dejan la
 * cookie de idioma en el valor correspondiente.
 *
 * NOTA: se cubren aqui las paginas publicas cuyos datos no dependen de
 * tablas (NOTICIA/PARTIDO/EQUIPO) ausentes del schema.sql de test, ya que
 * ese esquema se penso solo para los tests existentes antes de esta ronda
 * (auth/admin/app). Las paginas index/resultados/todasNoticias/listaEquipos,
 * que si consultan esas tablas, se han verificado manualmente (revision de
 * plantilla) en vez de con MockMvc, para no tener que rehacer el esquema de
 * base de datos de test como parte de esta tarea de internacionalizacion.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MultiIdiomaIntegrationTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {
            "/historia",
            "/estadisticasPalmares",
            "/obraSocial",
            "/contacto",
            "/tienda",
            "/politicaPrivacidad"
    })
    void paginasPublicasSeRenderizanEnCastellano(String ruta) throws Exception {

        mockMvc.perform(get(ruta))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/historia",
            "/estadisticasPalmares",
            "/obraSocial",
            "/contacto",
            "/tienda",
            "/politicaPrivacidad"
    })
    void paginasPublicasSeRenderizanEnValenciano(String ruta) throws Exception {

        mockMvc.perform(get(ruta).param("lang", "ca"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/historia",
            "/estadisticasPalmares",
            "/obraSocial",
            "/contacto",
            "/tienda",
            "/politicaPrivacidad"
    })
    void paginasPublicasSeRenderizanEnIngles(String ruta) throws Exception {

        mockMvc.perform(get(ruta).param("lang", "en"))
                .andExpect(status().isOk());
    }

    @Test
    void cambiarACastellanoDejaLaCookieDeIdiomaEnEsYElContenidoEnCastellano() throws Exception {

        // messages_es.properties: antes de crear ese fichero, "es" solo
        // funcionaba por el fallback implicito de ResourceBundleMessageSource
        // al bundle sin sufijo (messages.properties); este test cubre
        // explicitamente el camino "?lang=es" que faltaba.
        mockMvc.perform(get("/contacto").param("lang", "es"))
                .andExpect(status().isOk())
                .andExpect(cookie().value("idioma", "es"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Contacto")));
    }

    @Test
    void cambiarAValencianoDejaLaCookieDeIdiomaEnCa() throws Exception {

        mockMvc.perform(get("/contacto").param("lang", "ca"))
                .andExpect(status().isOk())
                .andExpect(cookie().value("idioma", "ca"));
    }

    @Test
    void cambiarAInglesDejaLaCookieDeIdiomaEnEn() throws Exception {

        mockMvc.perform(get("/contacto").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(cookie().value("idioma", "en"));
    }

    @Test
    void selectorDeIdiomaMuestraCastellanoValencianoEInglesNuncaCatala() throws Exception {

        mockMvc.perform(get("/contacto"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Castellano")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Valencià")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("English")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Català"))));
    }

    @Test
    void estadisticasPalmaresMuestraLaTemporada2026Y2027YElHistoricoConLligaComunitat() throws Exception {
        String html = mockMvc.perform(get("/estadisticasPalmares"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Tarjetas: la 2027 en curso va la primera y la 2026 es de descenso (15.º)
        int i2027 = html.indexOf("<h6>2027</h6>");
        int i2026 = html.indexOf("<h6>2026</h6>");
        org.assertj.core.api.Assertions.assertThat(i2027).isPositive().isLessThan(i2026);
        org.assertj.core.api.Assertions.assertThat(html.lastIndexOf("class=\"timeline-card", i2026))
                .isEqualTo(html.lastIndexOf("class=\"timeline-card descenso\"", i2026));
        org.assertj.core.api.Assertions.assertThat(html).contains("En curso").contains("15º");

        // Tabla: fila de Lliga Comunitat y Total nuevo; gráfico con 6 categorías
        org.assertj.core.api.Assertions.assertThat(html.replaceAll("\\s+", ""))
                .contains("<td>30</td><td>6</td><td>16</td><td>8</td><td>29</td><td>47</td><td>26</td>")
                .contains("<td>1768</td><td>709</td><td>647</td><td>412</td><td>2693</td><td>2373</td><td>2076</td>")
                .contains("[32,375,221,26,6,49]")
                .contains("[71,1017,702,94,26,166]");
    }
}
