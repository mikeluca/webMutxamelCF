package com.mikedev.mutxamelcf.mvc.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;

/**
 * Versiones de la app móvil que acepta el servidor, por plataforma, las fichas de las
 * tiendas y el tema de la pantalla de arranque de hoy. Público (/api/public/**): la app lo consulta antes de iniciar sesión.
 */
@RestController
@RequestMapping("/api/public/app")
public class PublicAppVersionController {

    private static final Logger logger = LoggerFactory.getLogger(PublicAppVersionController.class);

    private final String minimaAndroid;
    private final String minimaIos;
    private final String recomendadaAndroid;
    private final String recomendadaIos;
    private final String urlAndroid;
    private final String urlIos;
    private final PeriodoFestivoService periodoFestivoService;
    private final TemaArranque temaForzado;

    public PublicAppVersionController(
            @Value("${app.version.minima.android}") String minimaAndroid,
            @Value("${app.version.minima.ios}") String minimaIos,
            @Value("${app.version.recomendada.android}") String recomendadaAndroid,
            @Value("${app.version.recomendada.ios}") String recomendadaIos,
            @Value("${app.url.android}") String urlAndroid,
            @Value("${app.url.ios}") String urlIos,
            PeriodoFestivoService periodoFestivoService,
            @Value("${app.tema-arranque.forzado:}") String temaForzado) {

        this.minimaAndroid = minimaAndroid;
        this.minimaIos = minimaIos;
        this.recomendadaAndroid = recomendadaAndroid;
        this.recomendadaIos = recomendadaIos;
        this.urlAndroid = urlAndroid;
        this.urlIos = urlIos;
        this.periodoFestivoService = periodoFestivoService;
        this.temaForzado = interpretarForzado(temaForzado);
    }

    /** Vacío: sin forzar. Un valor que no es un tema se ignora (y se avisa en el log). */
    private static TemaArranque interpretarForzado(String valor) {

        try {
            return TemaArranque.desde(valor);
        } catch (IllegalArgumentException e) {
            logger.warn("app.tema-arranque.forzado='{}' no es un tema válido: se ignora", valor);
            return null;
        }
    }

    @GetMapping("/version")
    public Map<String, Object> version() {

        Map<String, Object> respuesta = new LinkedHashMap<>();

        respuesta.put("minimaAndroid", minimaAndroid);
        respuesta.put("minimaIos", minimaIos);
        respuesta.put("recomendadaAndroid", recomendadaAndroid);
        respuesta.put("recomendadaIos", recomendadaIos);
        respuesta.put("urlAndroid", urlAndroid);
        respuesta.put("urlIos", urlIos);
        // Siempre presente, aunque sea null
        respuesta.put("temaArranque", temaDeHoy());

        return respuesta;
    }

    private String temaDeHoy() {

        if (temaForzado != null) {
            return temaForzado.name();
        }

        try {

            TemaArranqueActivo activo = periodoFestivoService.temaActivoHoy();

            return activo == null || activo.tema() == null ? null : activo.tema().name();

        } catch (RuntimeException e) {
            // Público y de arranque: un fallo de la base de datos no puede impedir que la app compruebe su versión
            logger.error("No se ha podido calcular el tema de arranque", e);
            return null;
        }
    }
}
