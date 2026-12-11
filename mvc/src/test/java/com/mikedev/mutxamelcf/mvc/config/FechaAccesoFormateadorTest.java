package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class FechaAccesoFormateadorTest {

    private final FechaAccesoFormateador formateador = new FechaAccesoFormateador(
            Clock.fixed(Instant.parse("2026-12-11T17:00:00Z"), ZoneId.of("UTC")));

    @Test
    void sinValorEsNunca() {
        assertThat(formateador.formatear(null)).isEqualTo("Nunca");
    }

    @Test
    void deHoyYDeAyerLlevanLaHora() {
        assertThat(formateador.formatear(Timestamp.valueOf("2026-12-11 18:42:00"))).isEqualTo("Hoy, 18:42");
        assertThat(formateador.formatear(Timestamp.valueOf("2026-12-10 09:10:00"))).isEqualTo("Ayer, 09:10");
    }

    @Test
    void masAntiguaMuestraLaFechaConHora() {
        assertThat(formateador.formatear(Timestamp.valueOf("2026-12-09 23:59:00"))).isEqualTo("09/12/2026 23:59");
    }
}
