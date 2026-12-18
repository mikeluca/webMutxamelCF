package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NombreRivalTest {

    @Test
    void quitaLasSiglasComoLaApp() {
        assertThat(NombreRival.corto("C.D. Salesianos Alicante")).isEqualTo("Salesianos Alicante");
        assertThat(NombreRival.corto("Alicante Coty F.C.")).isEqualTo("Alicante Coty");
        assertThat(NombreRival.corto("C. F. Gata \"A\"")).isEqualTo("Gata \"A\"");
        assertThat(NombreRival.corto("U.D. Altea S.A.D.")).isEqualTo("Altea");
        assertThat(NombreRival.corto("CF Benidorm")).isEqualTo("Benidorm");
    }

    @Test
    void sinSiglasOElPropioMutxamelSeQuedaIgual() {
        assertThat(NombreRival.corto("Hércules")).isEqualTo("Hércules");
        assertThat(NombreRival.corto("Mutxamel C.F.")).isEqualTo("Mutxamel C.F.");
        assertThat(NombreRival.corto("C.D.")).isEqualTo("C.D.");
        assertThat(NombreRival.corto(null)).isEmpty();
    }
}
