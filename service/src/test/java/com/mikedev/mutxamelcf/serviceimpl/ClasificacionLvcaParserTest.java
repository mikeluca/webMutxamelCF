package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mikedev.mutxamelcf.model.FilaClasificacionVeteranos;
import com.mikedev.mutxamelcf.serviceimpl.ClasificacionLvcaParser.Competicion;

/**
 * El parser de la clasificación de la LVCA: el formato nuevo (Liga y Copa, con las páginas guardadas en
 * src/test/resources/lvca), la regla del nombre de la competición y los casos de error con HTML pequeño. El formato
 * antiguo se prueba con score-table-lvca.html en ImportacionVeteranosServiceImplH2Test.
 */
class ClasificacionLvcaParserTest {

    private static final String LIGA = "Liga Veteranos Ciudad de Alicante";

    private static byte[] fichero(String nombre) {
        try {
            return Files.readAllBytes(Path.of("src/test/resources/lvca/" + nombre));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] bytes(String html) {
        return html.getBytes(StandardCharsets.UTF_8);
    }

    private static final String CABECERA = "<th>Pos</th><th class=\"team\">Equipo</th><th>PJ</th><th>PG</th><th>PE</th>"
            + "<th>PP</th><th class=\"opt\">GF</th><th class=\"opt\">GC</th><th>DIF</th><th>Pts</th>"
            + "<th class=\"fo\">Últimos 5</th>";

    private static String fila(int pos, String equipo, int pj, int pg, int pe, int pp, int gf, int gc, String dif,
            int pts) {
        return "<tr><td class=\"n\">" + pos + "</td><td class=\"team\"><span class=\"team-in\"><img class=\"lvca-crest\""
                + " src=\"x.png\" alt=\"\"><span>" + equipo + "</span></span></td><td>" + pj + "</td><td>" + pg
                + "</td><td>" + pe + "</td><td>" + pp + "</td><td class=\"opt\">" + gf + "</td><td class=\"opt\">" + gc
                + "</td><td class=\"dif\">" + dif + "</td><td><span class=\"pts\">" + pts
                + "</span></td><td class=\"fo\"><i class=\"is-g\">G</i></td></tr>";
    }

    private static String panel(String h2, String nota, String cabecera, String... filas) {
        return "<div class=\"lvca-panel\"><div class=\"lvca-panel-head\">" + (h2 == null ? "" : "<h2>" + h2 + "</h2>")
                + (nota == null ? "" : "<span class=\"lvca-note\">" + nota + "</span>") + "</div><table class=\"lvca-standings\">"
                + "<thead><tr>" + cabecera + "</tr></thead><tbody>" + String.join("", filas) + "</tbody></table></div>";
    }

    private static byte[] pagina(String activo, String contenido) {
        return bytes("<html><body><div class=\"lvca-app\" data-vista=\"clasificacion\"><button class=\""
                + ("liga".equals(activo) ? "is-on" : "") + "\" data-c=\"liga\">🏆 Liga</button><button class=\""
                + ("copa".equals(activo) ? "is-on" : "") + "\" data-c=\"copa\">🏆 Copa</button>" + contenido
                + "</div></body></html>");
    }

    private static String ligaPequena(String h2, String nota) {
        return panel(h2, nota, CABECERA,
                fila(1, "AS Okta", 2, 2, 0, 0, 5, 1, "+4", 6),
                fila(2, "Mutxamel CFV", 2, 1, 0, 1, 3, 3, "0", 3));
    }

    // ------------------------------------------------------------------ ficheros guardados

    @Test
    void laLigaDelFormatoNuevoSeLeeConSusDoceEquiposYLaJornada() {

        List<Competicion> competiciones = ClasificacionLvcaParser.parsear(fichero("clasificacion-lvca-2026-12.html"));

        assertThat(competiciones).hasSize(1);

        Competicion liga = competiciones.get(0);

        assertThat(liga.nombre()).isEqualTo(LIGA);
        assertThat(liga.jornada()).isEqualTo(8);
        assertThat(liga.filas()).hasSize(12);

        FilaClasificacionVeteranos nuestro = liga.filas().get(5);
        assertThat(nuestro).isEqualTo(new FilaClasificacionVeteranos(6, "Mutxamel CFV", 7, 4, 2, 1, 14, 7, 7, 14, true));

        assertThat(liga.filas().get(0)).isEqualTo(new FilaClasificacionVeteranos(1, "AS Okta", 8, 7, 0, 1, 30, 12, 18, 21,
                false));

        FilaClasificacionVeteranos ultimo = liga.filas().get(11);
        assertThat(ultimo.equipo()).isEqualTo("Sporting Okta");
        assertThat(ultimo.dif()).isEqualTo(-33);
        assertThat(liga.filas()).filteredOn(FilaClasificacionVeteranos::esNuestro).hasSize(1);
    }

    @Test
    void laCopaDelFormatoNuevoSoloImportaElGrupoDelMutxamelConElNombreDeSiempre() {

        List<Competicion> competiciones = ClasificacionLvcaParser.parsear(fichero("clasificacion-lvca-copa-2026-12.html"));

        assertThat(competiciones).hasSize(1);

        Competicion copa = competiciones.get(0);

        assertThat(copa.nombre()).isEqualTo("Copa grupo C");
        assertThat(copa.jornada()).isNull();
        assertThat(copa.filas()).hasSize(3);
        assertThat(copa.filas().get(1)).isEqualTo(new FilaClasificacionVeteranos(2, "Mutxamel CFV", 0, 0, 0, 0, 0, 0, 0, 0,
                true));
        assertThat(copa.filas()).extracting(FilaClasificacionVeteranos::equipo)
                .containsExactly("Universidad Alicante", "Mutxamel CFV", "Sporting Okta");
        assertThat(copa.filas()).allSatisfy(f -> {
            assertThat(f.pj() + f.pg() + f.pe() + f.pp() + f.gf() + f.gc() + f.dif() + f.puntos()).isZero();
        });
    }

    // ------------------------------------------------------------------ nombre de la competición

    @Test
    void laReglaDelNombreDeLaCompeticion() {
        assertThat(ClasificacionLvcaParser.nombreCompeticion("Grupo C", true)).isEqualTo("Copa grupo C");
        assertThat(ClasificacionLvcaParser.nombreCompeticion("  Grupo   A ", true)).isEqualTo("Copa grupo A");
        assertThat(ClasificacionLvcaParser.nombreCompeticion("Copa grupo C", true)).isEqualTo("Copa grupo C");
        assertThat(ClasificacionLvcaParser.nombreCompeticion(LIGA, false)).isEqualTo(LIGA);
        assertThat(ClasificacionLvcaParser.nombreCompeticion("Grupo C", false)).isEqualTo("Grupo C");
    }

    @Test
    void unPanelDeLaCopaSeReconocePorLaRejillaOPorElBotonActivo() {

        // Dentro de div.lvca-copa-grid, aunque el botón activo sea otro.
        byte[] enRejilla = pagina("liga", "<div class=\"lvca-copa-grid\">" + ligaPequena("Grupo C", "Aún sin partidos") + "</div>");
        // Fuera de la rejilla pero con el botón de la Copa activo.
        byte[] botonCopa = pagina("copa", ligaPequena("Grupo C", "Aún sin partidos"));

        assertThat(ClasificacionLvcaParser.parsear(enRejilla)).extracting(Competicion::nombre).containsExactly("Copa grupo C");
        assertThat(ClasificacionLvcaParser.parsear(botonCopa)).extracting(Competicion::nombre).containsExactly("Copa grupo C");
        assertThat(ClasificacionLvcaParser.parsear(pagina("liga", ligaPequena(LIGA, null))))
                .extracting(Competicion::nombre).containsExactly(LIGA);
    }

    @Test
    void sinH2SeUsaElTextoDelBotonActivoSinElEmoji() {

        List<Competicion> competiciones = ClasificacionLvcaParser.parsear(pagina("liga", ligaPequena(null, null)));

        assertThat(competiciones).extracting(Competicion::nombre).containsExactly("Liga");
    }

    // ------------------------------------------------------------------ jornada y columnas

    @Test
    void laJornadaSeLeeDeLaNotaSinDistinguirMayusculasYSinNotaEsNula() {

        assertThat(ClasificacionLvcaParser.parsear(pagina("liga", ligaPequena(LIGA, "TRAS LA JORNADA  12"))).get(0).jornada())
                .isEqualTo(12);
        assertThat(ClasificacionLvcaParser.parsear(pagina("liga", ligaPequena(LIGA, "Aún sin partidos"))).get(0).jornada())
                .isNull();
        assertThat(ClasificacionLvcaParser.parsear(pagina("liga", ligaPequena(LIGA, null))).get(0).jornada()).isNull();
    }

    @Test
    void lasColumnasSeBuscanPorLaCabeceraAunqueVenganEnOtroOrden() {

        // Pts y DIF delante, Pos al final y una columna nueva por medio.
        String cabecera = "<th>Pts</th><th>DIF</th><th>Racha</th><th class=\"team\">Equipo</th><th>PE</th><th>PP</th>"
                + "<th>PJ</th><th>PG</th><th>GC</th><th>GF</th><th>Pos</th>";
        String f1 = "<tr><td><span class=\"pts\">6</span></td><td>+4</td><td>?</td><td class=\"team\"><span class=\"team-in\">"
                + "<span>AS Okta</span></span></td><td>0</td><td>0</td><td>2</td><td>2</td><td>1</td><td>5</td><td>1</td></tr>";
        String f2 = "<tr><td><span class=\"pts\">3</span></td><td>−4</td><td>?</td><td class=\"team\"><span class=\"team-in\">"
                + "<span>Mutxamel CFV</span></span></td><td>0</td><td>1</td><td>2</td><td>1</td><td>5</td><td>1</td><td>2</td></tr>";

        List<FilaClasificacionVeteranos> filas = ClasificacionLvcaParser
                .parsear(pagina("liga", panel(LIGA, "Tras la jornada 2", cabecera, f1, f2))).get(0).filas();

        assertThat(filas.get(0)).isEqualTo(new FilaClasificacionVeteranos(1, "AS Okta", 2, 2, 0, 0, 5, 1, 4, 6, false));
        assertThat(filas.get(1)).isEqualTo(new FilaClasificacionVeteranos(2, "Mutxamel CFV", 2, 1, 0, 1, 1, 5, -4, 3, true));
    }

    // ------------------------------------------------------------------ errores

    @Test
    void sinLaColumnaPtsEsUnaTablaIncompletaConElNombreDeLaColumna() {

        String sinPts = CABECERA.replace("<th>Pts</th>", "");

        assertThatThrownBy(() -> ClasificacionLvcaParser.parsear(pagina("liga",
                panel(LIGA, "Tras la jornada 2", sinPts, fila(1, "AS Okta", 2, 2, 0, 0, 5, 1, "+4", 6),
                        fila(2, "Mutxamel CFV", 2, 1, 0, 1, 3, 3, "0", 3)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith(ClasificacionLvcaParser.NO_ES_LA_PAGINA)
                .hasMessageContaining("incompleta").hasMessageContaining("PTS");
    }

    @Test
    void unaTablaSinElMutxamelSeIgnoraSinValidarla() {

        // La del otro grupo tiene la columna PTS rota y un dato que no es un número: no se mira.
        String rota = panel("Grupo A", "Aún sin partidos", CABECERA.replace("<th>Pts</th>", ""),
                "<tr><td>x</td><td class=\"team\"><span class=\"team-in\"><span>Otro</span></span></td></tr>");

        List<Competicion> competiciones = ClasificacionLvcaParser.parsear(pagina("copa",
                "<div class=\"lvca-copa-grid\">" + rota + ligaPequena("Grupo C", "Aún sin partidos") + "</div>"));

        assertThat(competiciones).extracting(Competicion::nombre).containsExactly("Copa grupo C");
    }

    @Test
    void unaPaginaConTablasPeroSinElMutxamelDaListaVacia() {
        String sin = panel(LIGA, null, CABECERA, fila(1, "AS Okta", 1, 1, 0, 0, 1, 0, "+1", 3),
                fila(2, "Otro", 1, 0, 0, 1, 0, 1, "-1", 0));

        assertThat(ClasificacionLvcaParser.parsear(pagina("liga", sin))).isEmpty();
    }

    @Test
    void unaTablaConUnSoloEquipoEsError() {
        String una = panel(LIGA, null, CABECERA, fila(1, "Mutxamel CFV", 1, 1, 0, 0, 1, 0, "+1", 3));

        assertThatThrownBy(() -> ClasificacionLvcaParser.parsear(pagina("liga", una)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("menos de 2 equipos");
    }

    @Test
    void sinNingunDeLosDosFormatosEsElErrorDeSiempre() {
        for (byte[] basura : new byte[][] { null, new byte[0], bytes("<html><body><p>Hola</p></body></html>"),
                bytes("<ul class=\"nav-tabs\"></ul>") }) {

            assertThatThrownBy(() -> ClasificacionLvcaParser.parsear(basura)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(ClasificacionLvcaParser.NO_ES_LA_PAGINA);
        }
    }

    @Test
    void elFormatoAntiguoSigueReconocido() {
        List<Competicion> competiciones = ClasificacionLvcaParser.parsear(fichero("score-table-lvca.html"));

        assertThat(competiciones).extracting(Competicion::nombre).containsExactly(LIGA, "Copa grupo C");
        assertThat(competiciones).allSatisfy(c -> assertThat(c.jornada()).isNull());
    }
}
