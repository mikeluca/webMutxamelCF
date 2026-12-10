package com.mikedev.mutxamelcf.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** La regla única del rival retirado. */
class RivalRetiradoTest {

    @Test
    void reconoceRetiradoYRetiradaSinDistinguirMayusculasNiTildes() {
        assertThat(RivalRetirado.es("C.D. Ejemplo (Retirado)")).isTrue();
        assertThat(RivalRetirado.es("RETIRADO")).isTrue();
        assertThat(RivalRetirado.es("retirado")).isTrue();
        assertThat(RivalRetirado.es("U.D. Algo (retirada)")).isTrue();
        assertThat(RivalRetirado.es("Retirada")).isTrue();
        assertThat(RivalRetirado.es("C.F. Ejemplo (RETIRÁDO)")).isTrue();
        assertThat(RivalRetirado.es("  (Retirado)  ")).isTrue();
    }

    @Test
    void unRivalNormalNoEsRetirado() {
        assertThat(RivalRetirado.es("C.D. Ejemplo")).isFalse();
        assertThat(RivalRetirado.es("Pego C.F.")).isFalse();
        assertThat(RivalRetirado.es("")).isFalse();
        assertThat(RivalRetirado.es("   ")).isFalse();
        assertThat(RivalRetirado.es(null)).isFalse();
    }

    @Test
    void elPartidoYLosRecordsUsanLaMismaRegla() {
        Partido partido = new Partido();

        partido.setRival("C.D. Ejemplo (Retirado)");
        assertThat(partido.isRivalRetirado()).isTrue();

        partido.setRival("C.D. Ejemplo");
        assertThat(partido.isRivalRetirado()).isFalse();

        assertThat(new PartidoCoordinacion(1L, 2L, "Alevín A", "RETIRADO", java.time.LocalDate.now(), "11:00", true,
                false, null, null, false).rivalRetirado()).isTrue();
    }

    @Test
    void elFragmentoSqlEsLaMismaReglaParaLaColumnaIndicada() {
        assertThat(RivalRetirado.sqlNoRetirado("P.RIVAL"))
                .isEqualTo("(P.RIVAL IS NULL OR UPPER(P.RIVAL) NOT LIKE '%RETIRAD%')");
    }
}
