package com.mikedev.mutxamelcf.mvc.communication;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Las plantillas de emails van en UTF-8 y se leen con un lector UTF-8 (ver docs/codificacion.md). */
class PlantillasEmailUtf8Test {

    @Test
    void unaClaveConTildeSeLeeBien() {
        assertThat(PlantillasEmail.texto("es", "codigoRecuperacion.asunto")).isEqualTo("Código para cambiar tu contraseña");
    }
}
