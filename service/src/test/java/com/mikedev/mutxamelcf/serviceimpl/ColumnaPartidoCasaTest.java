package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ColumnaPartidoCasaTest {

    private static final String ELS_OMS = "Polideportivo Mutxamel \"Els Oms\" Fútbol";

    @Test
    void futbol11EnElsOmsVaALaColumnaF11() {
        assertThat(ColumnaPartidoCasa.de(ELS_OMS, "F11")).isEqualTo(ColumnaPartidoCasa.F11);
        assertThat(ColumnaPartidoCasa.de("Camp Nou Los Olmos", "F11")).isEqualTo(ColumnaPartidoCasa.F11);
    }

    @Test
    void futbol8YFutbol5EnElsOmsVanALaColumnaF8() {
        assertThat(ColumnaPartidoCasa.de(ELS_OMS, "F8")).isEqualTo(ColumnaPartidoCasa.F8);
        assertThat(ColumnaPartidoCasa.de(ELS_OMS, "F5")).isEqualTo(ColumnaPartidoCasa.F8);
        assertThat(ColumnaPartidoCasa.de(ELS_OMS, null)).isEqualTo(ColumnaPartidoCasa.F8);
    }

    @Test
    void elPabellonVaALaColumnaSalaSinMirarMayusculasNiTildes() {
        assertThat(ColumnaPartidoCasa.de("Pabellón Municipal", "F8")).isEqualTo(ColumnaPartidoCasa.SALA);
        assertThat(ColumnaPartidoCasa.de("PABELLON", "F11")).isEqualTo(ColumnaPartidoCasa.SALA);
        assertThat(ColumnaPartidoCasa.de("Els Oms Fútbol SALA", "F8")).isEqualTo(ColumnaPartidoCasa.SALA);
    }

    @Test
    void elHogarProvincialVaALaColumnaHogar() {
        assertThat(ColumnaPartidoCasa.de("Hogar Provincial de Alicante", "F8")).isEqualTo(ColumnaPartidoCasa.HOGAR);
        assertThat(ColumnaPartidoCasa.de("HOGAR PROVINCIAL", "F11")).isEqualTo(ColumnaPartidoCasa.HOGAR);
    }

    @Test
    void cualquierOtroCampoOSinCampoVaAOtros() {
        assertThat(ColumnaPartidoCasa.de("Campo Mpal. de Mutxamel", "F11")).isEqualTo(ColumnaPartidoCasa.OTROS);
        assertThat(ColumnaPartidoCasa.de(null, "F11")).isEqualTo(ColumnaPartidoCasa.OTROS);
        assertThat(ColumnaPartidoCasa.de("  ", "F8")).isEqualTo(ColumnaPartidoCasa.OTROS);
    }
}
