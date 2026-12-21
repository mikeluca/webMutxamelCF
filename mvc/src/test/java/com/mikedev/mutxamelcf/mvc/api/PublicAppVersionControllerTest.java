package com.mikedev.mutxamelcf.mvc.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;

class PublicAppVersionControllerTest {

    @Test
    void devuelveLasVersionesYLasUrlsConfiguradas() {
        PublicAppVersionController controller = new PublicAppVersionController(
                "1.0.2", "1.0.3", "1.0.4", "1.0.5", "https://play/x", "https://apple/x", mock(PeriodoFestivoService.class), "");

        Map<String, Object> version = controller.version();

        assertThat(version).containsEntry("minimaAndroid", "1.0.2")
                .containsEntry("minimaIos", "1.0.3")
                .containsEntry("recomendadaAndroid", "1.0.4")
                .containsEntry("recomendadaIos", "1.0.5")
                .containsEntry("urlAndroid", "https://play/x")
                .containsEntry("urlIos", "https://apple/x")
                .containsEntry("temaArranque", null)
                .hasSize(7);
    }

    /**
     * Con los valores del application.properties real: minima 1.0.18 y recomendada 1.0.18 en iOS y
     * Android (1.0.18 ya publicada en Google Play y en la App Store).
     */
    @Test
    void conLasPropiedadesDelFicheroRealPublicaMinima1_0_18YRecomendada1_0_18() throws IOException {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addLast(new ResourcePropertySource("classpath:application.properties"));
        // Si APP_URL_IOS estuviera definida en la maquina, ganaria sobre el valor por defecto del fichero.
        assertThat(System.getenv("APP_URL_IOS")).isNull();

        PublicAppVersionController controller = new PublicAppVersionController(
                env.getRequiredProperty("app.version.minima.android"),
                env.getRequiredProperty("app.version.minima.ios"),
                env.getRequiredProperty("app.version.recomendada.android"),
                env.getRequiredProperty("app.version.recomendada.ios"),
                env.getRequiredProperty("app.url.android"),
                env.getRequiredProperty("app.url.ios"), mock(PeriodoFestivoService.class),
                env.getProperty("app.tema-arranque.forzado", ""));

        assertThat(controller.version())
                .containsEntry("minimaIos", "1.0.18")
                .containsEntry("recomendadaIos", "1.0.18")
                .containsEntry("minimaAndroid", "1.0.18")
                .containsEntry("recomendadaAndroid", "1.0.18")
                .containsEntry("urlIos", "https://apps.apple.com/es/app/mutxamel-cf/id6820570960")
                .containsEntry("urlAndroid", "https://play.google.com/store/apps/details?id=com.mutxamelcf.app");
    }

    private static PublicAppVersionController conTema(PeriodoFestivoService servicio, String forzado) {
        return new PublicAppVersionController("1", "1", "1", "1", "a", "b", servicio, forzado);
    }

    @Test
    void devuelveElTemaActivoDeHoyYLaClaveSiempreEstaAunqueSeaNull() {
        PeriodoFestivoService servicio = mock(PeriodoFestivoService.class);

        assertThat(conTema(servicio, "").version()).containsKey("temaArranque").containsEntry("temaArranque", null);

        when(servicio.temaActivoHoy()).thenReturn(new TemaArranqueActivo(TemaArranque.NAVIDAD, "Navidad",
                LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6)));

        assertThat(conTema(servicio, "").version()).containsEntry("temaArranque", "NAVIDAD");
    }

    @Test
    void laPropiedadForzadaTienePrioridadSobreElCalculadoYUnValorInvalidoSeIgnora() {
        PeriodoFestivoService servicio = mock(PeriodoFestivoService.class);
        when(servicio.temaActivoHoy()).thenReturn(new TemaArranqueActivo(TemaArranque.NAVIDAD, "Navidad",
                LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 6)));

        assertThat(conTema(servicio, "CANCER_MAMA").version()).containsEntry("temaArranque", "CANCER_MAMA");
        assertThat(conTema(servicio, "NOEXISTE").version()).containsEntry("temaArranque", "NAVIDAD");
    }

    @Test
    void unFalloAlCalcularElTemaDaNullYNoRompeLaRespuesta() {
        PeriodoFestivoService servicio = mock(PeriodoFestivoService.class);
        when(servicio.temaActivoHoy()).thenThrow(new IllegalStateException("base de datos"));

        assertThat(conTema(servicio, "").version()).containsEntry("temaArranque", null).containsKey("urlIos");
    }

    @Test
    void laPropiedadForzadaEstaVaciaPorDefectoYNoSePoneEnProduccion() throws IOException {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addLast(new ResourcePropertySource("classpath:application.properties"));

        assertThat(env.getProperty("app.tema-arranque.forzado", "")).isEmpty();
        assertThat(new String(getClass().getResourceAsStream("/application-prod.properties").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("tema-arranque");
    }
}
