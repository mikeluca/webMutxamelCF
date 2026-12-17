package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class FinDeSemanaTest {

    // Semana del lunes 19 al domingo 25 de octubre de 2026; viernes 16, 23 y 30.
    private static final LocalDate VIERNES_ANTERIOR = LocalDate.of(2026, 10, 16);
    private static final LocalDate VIERNES = LocalDate.of(2026, 10, 23);
    private static final LocalDate SIGUIENTE = LocalDate.of(2026, 10, 30);

    @Test
    void elLunesEsElFinDelFinDeSemanaEnCurso() {
        assertThat(FinDeSemana.viernes(LocalDate.of(2026, 10, 19))).isEqualTo(VIERNES_ANTERIOR);
        assertThat(FinDeSemana.viernes(LocalDate.of(2026, 10, 26))).isEqualTo(VIERNES);
    }

    @Test
    void deMartesAJuevesEsElProximo() {
        for (int dia = 20; dia <= 22; dia++) {
            assertThat(FinDeSemana.viernes(LocalDate.of(2026, 10, dia))).as("día %d", dia).isEqualTo(VIERNES);
        }
    }

    @Test
    void deViernesADomingoEsElActual() {
        for (int dia = 23; dia <= 25; dia++) {
            assertThat(FinDeSemana.viernes(LocalDate.of(2026, 10, dia))).as("día %d", dia).isEqualTo(VIERNES);
        }

        assertThat(FinDeSemana.viernes(LocalDate.of(2026, 10, 27))).isEqualTo(SIGUIENTE);
    }

    @Test
    void elLunesEsElViernesMasTres() {
        assertThat(FinDeSemana.lunes(VIERNES)).isEqualTo(LocalDate.of(2026, 10, 26));
        assertThat(FinDeSemana.lunes(LocalDate.of(2026, 10, 30))).isEqualTo(LocalDate.of(2026, 11, 2));
    }

    @Test
    void contieneDelViernesAlLunes() {
        assertThat(FinDeSemana.contiene(VIERNES, LocalDate.of(2026, 10, 22))).isFalse();
        assertThat(FinDeSemana.contiene(VIERNES, VIERNES)).isTrue();
        assertThat(FinDeSemana.contiene(VIERNES, LocalDate.of(2026, 10, 25))).isTrue();
        assertThat(FinDeSemana.contiene(VIERNES, LocalDate.of(2026, 10, 26))).isTrue();
        assertThat(FinDeSemana.contiene(VIERNES, LocalDate.of(2026, 10, 27))).isFalse();
    }

    @Test
    void terminaDespuesDelLunes() {
        assertThat(FinDeSemana.terminado(VIERNES, LocalDate.of(2026, 10, 26))).isFalse();
        assertThat(FinDeSemana.terminado(VIERNES, LocalDate.of(2026, 10, 27))).isTrue();
        assertThat(FinDeSemana.terminado(VIERNES, LocalDate.of(2026, 10, 25))).isFalse();
    }
}
