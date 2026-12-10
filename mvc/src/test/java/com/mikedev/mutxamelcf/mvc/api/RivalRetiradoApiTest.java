package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mikedev.mutxamelcf.model.PartidoDTO;

/** Los partidos de la API llevan rivalRetirado: la app pone "Rival retirado" y no pide convocatoria ni resultado. */
class RivalRetiradoApiTest {

    private static JsonNode json(String rival) {
        PartidoDTO partido = new PartidoDTO();
        partido.setId(30L);
        partido.setRival(rival);

        return new ObjectMapper().valueToTree(partido);
    }

    @Test
    void unRivalRetiradoSaleConRivalRetiradoTrue() {
        assertThat(json("C.D. Ejemplo (Retirado)").get("rivalRetirado").asBoolean()).isTrue();
        assertThat(json("RETIRADA").get("rivalRetirado").asBoolean()).isTrue();
    }

    @Test
    void unRivalNormalSaleConRivalRetiradoFalse() {
        assertThat(json("Pego C.F.").get("rivalRetirado").asBoolean()).isFalse();
        assertThat(json(null).get("rivalRetirado").asBoolean()).isFalse();
    }
}
