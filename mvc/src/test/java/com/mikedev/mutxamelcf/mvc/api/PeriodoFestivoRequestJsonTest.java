package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;

/** El JSON de la app 1.0.19 sigue deserializando aunque lleve tema y solo tema (el servicio los rechaza con un 400). */
class PeriodoFestivoRequestJsonTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void sinLosCamposQuedanANull() throws Exception {
        PeriodoFestivoRequest r = mapper.readValue(
                "{\"nombre\":\"Navidad\",\"fechaInicio\":\"2026-12-22\",\"fechaFin\":\"2027-01-06\",\"todoElClub\":true}",
                PeriodoFestivoRequest.class);

        assertThat(r.getTemaArranque()).isNull();
        assertThat(r.getSoloTema()).isNull();
    }

    @Test
    void conTemaANullYSoloTemaFalseLosLee() throws Exception {
        PeriodoFestivoRequest r = mapper.readValue("{\"nombre\":\"x\",\"temaArranque\":null,\"soloTema\":false}",
                PeriodoFestivoRequest.class);

        assertThat(r.getTemaArranque()).isNull();
        assertThat(r.getSoloTema()).isFalse();
    }

    @Test
    void conTemaYSoloTemaLosLee() throws Exception {
        PeriodoFestivoRequest r = mapper.readValue("{\"temaArranque\":\"REYES\",\"soloTema\":true}",
                PeriodoFestivoRequest.class);

        assertThat(r.getTemaArranque()).isEqualTo("REYES");
        assertThat(r.getSoloTema()).isTrue();
    }
}
