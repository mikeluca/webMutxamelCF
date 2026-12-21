package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/** Las pantallas del panel con foto cargan el ayudante común, aceptan solo JPEG/PNG/WEBP y llevan el máximo en un data-. */
class PanelImagenesPlantillasTest {

    private static String leer(String ruta) throws IOException {
        return new ClassPathResource(ruta).getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void jugadoresCuerpoTecnicoYNoticiasCarganPanelFetchYLimitanLaImagen() throws IOException {
        for (String pantalla : List.of("jugadores", "cuerpo-tecnico", "noticias")) {
            String html = leer("templates/admin/" + pantalla + ".html");

            assertThat(html).as(pantalla).contains("/js/panel-fetch.js");
            assertThat(html).as(pantalla).contains("accept=\"image/jpeg,image/png,image/webp\"");
            assertThat(html).as(pantalla).doesNotContain("accept=\"image/*\"");
            assertThat(html).as(pantalla).contains("data-max-bytes=${tamanoMaximoImagen}");
            assertThat(html).as(pantalla).doesNotContain(".catch(console.error)");
        }
    }

    @Test
    void elAyudanteInterpretaLasRespuestasQueNoSonJson() throws IOException {
        String js = leer("static/js/panel-fetch.js");

        assertThat(js).contains("JSON.parse").contains("La imagen pesa demasiado.").contains("Error del servidor.")
                .contains("La sesi\\u00f3n ha caducado.").contains("No se ha podido enviar.").contains("sesionCaducada")
                .contains("Recargar");
    }

    @Test
    void elMaximoSaleDelServidor() {
        assertThat(AdminViewSupport.TAMANO_MAXIMO_FOTO).isEqualTo(5L * 1024 * 1024);
        assertThat(AdminViewSupport.TAMANO_MAXIMO_IMAGEN_NOTICIA).isEqualTo(2L * 1024 * 1024);
    }
}
