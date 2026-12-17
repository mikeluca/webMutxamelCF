package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class TextoPublicacionRedesTest {

    @Test
    void terminanConLosHashtagsDelClub() {

        LocalDate viernes = LocalDate.of(2026, 11, 14);

        assertThat(TextoPublicacionRedes.previa(viernes, viernes.plusDays(3)))
                .endsWith("#somMTX #mareaAzul #MutxamelCF")
                .contains("del 14 al 17 de noviembre");
        assertThat(TextoPublicacionRedes.resultados(viernes, viernes.plusDays(3)))
                .endsWith("#somMTX #mareaAzul #MutxamelCF");
    }

    @Test
    void elFinDeSemanaDeViernesALunesDiceDelViernesAlLunes() {

        LocalDate viernes = LocalDate.of(2026, 11, 13);

        assertThat(TextoPublicacionRedes.previa(viernes, FinDeSemana.lunes(viernes)))
                .contains("del 13 al 16 de noviembre");
    }

    @Test
    void elPeriodoQueCruzaDeMesLoDiceCompleto() {

        assertThat(TextoPublicacionRedes.periodo(LocalDate.of(2026, 10, 30), LocalDate.of(2026, 11, 2)))
                .isEqualTo("del 30 de octubre al 2 de noviembre");
    }
}
