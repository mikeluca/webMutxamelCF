package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import com.google.firebase.FirebaseApp;

/**
 * Spring Boot lee application*.properties como ISO-8859-1: una tilde literal guardada en UTF-8 sale rota ("CanciÃ³n"). Los
 * valores llevan escapes Unicode (\\uXXXX); solo los comentarios pueden llevar tildes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PropiedadesAsciiTest {

    @MockBean
    private FirebaseApp firebaseApp;

    @Value("${fanzone.cancion.titulo}")
    private String tituloDeLaCancion;

    @Autowired
    private org.springframework.core.env.Environment entorno;

    @Autowired
    private org.springframework.test.web.servlet.MockMvc mockMvc;

    @Test
    void elTituloDeLaCancionSeLeeConSuTildeBien() {
        assertThat(tituloDeLaCancion).isEqualTo("Canción del Mutxamel CF");
        assertThat(entorno.getProperty("fanzone.cancion.titulo")).isEqualTo("Canción del Mutxamel CF");
    }

    @Test
    void laApiDeLaCancionDevuelveElTituloConSuTildeBien() throws Exception {
        // Como la lee la aplicación (application.properties como ISO-8859-1) y como sale en el JSON
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/public/fanzone/cancion"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.titulo")
                        .value("Canción del Mutxamel CF"));
    }

    @Test
    void ningunValorDeApplicationPropertiesLlevaCaracteresNoAscii() throws IOException {

        Path recursos = Paths.get("src", "main", "resources");
        List<String> fallos = new ArrayList<>();
        int ficheros = 0;

        try (DirectoryStream<Path> propiedades = Files.newDirectoryStream(recursos, "application*.properties")) {

            for (Path fichero : propiedades) {

                ficheros++;

                List<String> lineas = Files.readAllLines(fichero, StandardCharsets.ISO_8859_1);

                for (int i = 0; i < lineas.size(); i++) {

                    String linea = lineas.get(i);
                    String sinSangria = linea.stripLeading();

                    // Los comentarios (# y !) pueden llevar tildes: nadie los interpreta
                    if (sinSangria.startsWith("#") || sinSangria.startsWith("!")) {
                        continue;
                    }

                    if (linea.chars().anyMatch(c -> c > 127)) {
                        fallos.add(fichero.getFileName() + ":" + (i + 1) + " -> " + linea);
                    }
                }
            }
        }

        assertThat(ficheros).as("ficheros application*.properties encontrados en " + recursos.toAbsolutePath())
                .isGreaterThanOrEqualTo(3);
        assertThat(fallos)
                .as("Estas líneas tienen caracteres no ASCII (application*.properties se lee como ISO-8859-1): "
                        + "hay que escribirlos con \\uXXXX, p. ej. ó = \\u00f3, á = \\u00e1, é = \\u00e9, í = \\u00ed, "
                        + "ú = \\u00fa, ñ = \\u00f1")
                .isEmpty();
    }
}
