package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.MessageSource;
import org.springframework.test.context.ActiveProfiles;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.serviceimpl.TextosAvisos;

/**
 * Los ficheros de textos SÍ van en UTF-8 (a diferencia de application*.properties, que Spring Boot lee como ISO-8859-1): los
 * carga un lector UTF-8 (MessageSource de Spring, PlantillasEmail y TextosAvisos). Ver docs/codificacion.md.
 */
@SpringBootTest
@ActiveProfiles("test")
class TextosUtf8Test {

    @MockBean
    private FirebaseApp firebaseApp;

    @Autowired
    private MessageSource messageSource;

    @Test
    void messagesSeLeeEnUtf8ConSusTildes() {
        assertThat(messageSource.getMessage("nav.iniciarSesion", null, new Locale("es"))).isEqualTo("Iniciar Sesión");
        assertThat(messageSource.getMessage("nav.abrirNavegacion", null, new Locale("es"))).isEqualTo("Abrir navegación");
    }

    @Test
    void losAvisosSeLeenEnUtf8ConSusTildes() {
        assertThat(new TextosAvisos().plantilla("es", "convocatoria.nueva.jugador")).contains("Citación:");
    }

    @Test
    void losFicherosDeTextosSonUtf8ValidoSinBomYSinTextoMalCodificado() throws IOException {

        List<Path> ficheros = new ArrayList<>();

        Path recursos = Paths.get("src", "main", "resources");

        añadir(ficheros, recursos, "messages*.properties");
        añadir(ficheros, recursos.resolve("emails"), "*.properties");
        añadir(ficheros, Paths.get("..", "service", "src", "main", "resources", "i18n"), "avisos_*.properties");

        assertThat(ficheros).as("ficheros de textos encontrados").hasSizeGreaterThanOrEqualTo(10);

        for (Path fichero : ficheros) {

            byte[] bytes = Files.readAllBytes(fichero);

            assertThat(bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                    && (bytes[2] & 0xFF) == 0xBF).as(fichero + " no debe llevar BOM").isFalse();

            String texto;

            try {
                texto = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new AssertionError(fichero + " no es UTF-8 válido", e);
            }

            // "ó" guardada en UTF-8 y leída como Latin-1 sale "Ã³": señal de un fichero guardado dos veces
            assertThat(texto).as(fichero + " tiene texto mal codificado (Ã seguido de un carácter raro)")
                    .doesNotContainPattern("Ã[\\u0080-\\u00BF]");
        }
    }

    private static void añadir(List<Path> ficheros, Path carpeta, String patron) throws IOException {
        try (DirectoryStream<Path> flujo = Files.newDirectoryStream(carpeta, patron)) {
            flujo.forEach(ficheros::add);
        }
    }
}
