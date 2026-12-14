package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.mikedev.mutxamelcf.model.ActaFfcv;
import com.mikedev.mutxamelcf.model.ActaFfcv.CambioActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.GolActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.JugadorActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TarjetaActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TipoTarjeta;

/** El acta real de Teulada - Mutxamel (jornada 13, partido.php?cod_partido=26474938), guardada desde el navegador. */
class ActaFfccParserTest {

    static final Path EJEMPLO = Path.of("src", "test", "resources", "ffcv", "acta-ffcv-teulada-mutxamel-j13.html");

    private static ActaFfcv acta;

    @BeforeAll
    static void leer() throws IOException {
        acta = ActaFfccParser.parsear(Files.readAllBytes(EJEMPLO));
    }

    @Test
    void cabecera() {
        assertThat(acta.codacta()).isEqualTo(26474938L);
        assertThat(acta.competicion()).isEqualTo("Primera FFCV");
        assertThat(acta.grupo()).isEqualTo("Grup - 4");
        assertThat(acta.jornada()).isEqualTo(13);
        assertThat(acta.fecha()).isEqualTo("2026-12-13");
        assertThat(acta.hora()).isEqualTo("17:00");
        assertThat(acta.campo()).contains("Teulada");
        assertThat(acta.cerrada()).isTrue();
        assertThat(acta.suspendido()).isFalse();
        assertThat(acta.local().equipo()).contains("Teulada");
        assertThat(acta.visitante().equipo()).contains("Mutxamel");
        assertThat(acta.local().goles()).isEqualTo(1);
        assertThat(acta.visitante().goles()).isEqualTo(6);
    }

    @Test
    void alineacion11TitularesY7SuplentesPorEquipo() {
        for (var lado : List.of(acta.local(), acta.visitante())) {
            assertThat(lado.jugadores().stream().filter(JugadorActa::titular)).hasSize(11);
            assertThat(lado.jugadores().stream().filter(JugadorActa::suplente)).hasSize(7);
        }
    }

    @Test
    void golesDelMutxamelConElPenaltiDePlanelles() {
        List<GolActa> goles = acta.visitante().goleadores();

        assertThat(goles).extracting(GolActa::minuto).containsExactly(17, 24, 52, 67, 85, 87);
        assertThat(goles).extracting(GolActa::nombre).containsExactly("FERNANDEZ RODRIGUEZ, JUAN",
                "PLANELLES MOYA, JAVIER", "TOMAS ROSALES, CARLOS", "GARCIA GERARDINI, IÑAKI",
                "DOMINGUEZ SANCHEZ, RAUL", "MENDES, GUILHERM");
        assertThat(goles).filteredOn(GolActa::penalti).extracting(GolActa::nombre)
                .containsExactly("PLANELLES MOYA, JAVIER");
        assertThat(goles).noneMatch(GolActa::tipoDesconocido);
        assertThat(acta.avisos()).isEmpty();
    }

    @Test
    void golDelRivalDePenalti() {
        assertThat(acta.local().goleadores()).singleElement().satisfies(g -> {
            assertThat(g.nombre()).isEqualTo("KONE, KARIM");
            assertThat(g.minuto()).isEqualTo(60);
            assertThat(g.penalti()).isTrue();
        });
        assertThat(acta.local().jugadores()).anyMatch(j -> j.nombre().equals("KONE, KARIM") && j.dorsal() == 7);
    }

    @Test
    void seisCambiosDelMutxamelElPrimeroMoyaPorOrtizEnElMinuto41() {
        List<CambioActa> cambios = acta.visitante().cambios();

        assertThat(cambios).hasSize(6);
        assertThat(cambios.get(0)).satisfies(c -> {
            assertThat(c.minuto()).isEqualTo(41);
            assertThat(c.dorsalEntra()).isEqualTo(15);
            assertThat(c.nombreEntra()).startsWith("MOYA");
            assertThat(c.dorsalSale()).isEqualTo(5);
            assertThat(c.nombreSale()).startsWith("ORTIZ");
        });
    }

    @Test
    void amarillasDelMutxamelSinLaDelEntrenador() {
        List<TarjetaActa> tarjetas = acta.visitante().tarjetas();

        assertThat(tarjetas).extracting(TarjetaActa::tipo).containsOnly(TipoTarjeta.AMARILLA);
        assertThat(tarjetas).extracting(TarjetaActa::nombre).containsExactly("HADDAD BOUCHEMA, DANYL",
                "MARTINEZ ORTOLA, PABLO", "ORTIZ SANCHEZ, ANGEL", "KORNILOV, DANIEL", "LOBOA ARROYO, JHON ALEXANDER");
        assertThat(tarjetas).extracting(TarjetaActa::minuto).containsExactly(13, 27, 32, 59, 61);
        // GOMIS SELLES, PABLO (32') es el entrenador: no es un jugador del acta.
        assertThat(tarjetas).noneMatch(t -> t.nombre().startsWith("GOMIS"));
    }

    @Test
    void tarjetasDelRivalConLaRojaDirectaYLaSegundaAmarillaYSinLosTecnicos() {
        List<TarjetaActa> tarjetas = acta.local().tarjetas();

        assertThat(tarjetas).noneMatch(t -> t.nombre().startsWith("RIBES"));
        assertThat(tarjetas).anySatisfy(t -> {
            assertThat(t.nombre()).startsWith("BLASCO");
            assertThat(t.dorsal()).isEqualTo(13);
            assertThat(t.minuto()).isEqualTo(20);
            assertThat(t.tipo()).isEqualTo(TipoTarjeta.ROJA);
        });
        assertThat(tarjetas).anySatisfy(t -> {
            assertThat(t.nombre()).startsWith("IVARS");
            assertThat(t.dorsal()).isEqualTo(28);
            assertThat(t.minuto()).isEqualTo(45);
            assertThat(t.adicional()).isEqualTo(3);
            assertThat(t.tipo()).isEqualTo(TipoTarjeta.SEGUNDA_AMARILLA);
        });
        // Ivars también vio la primera amarilla (22').
        assertThat(tarjetas).anyMatch(t -> t.nombre().startsWith("IVARS") && t.tipo() == TipoTarjeta.AMARILLA
                && t.minuto() == 22);
    }

    @Test
    void lasTarjetasCuadranConAmonestacionesYExpulsiones() {
        assertThat(acta.avisos()).noneMatch(a -> a.contains("no cuadran"));
    }

    @Test
    void siFaltaElJsonDaUnMensajeClaro() {
        assertThatThrownBy(() -> ActaFfccParser.parsear("<html><body>hola</body></html>".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ficha de partido");
        assertThatThrownBy(() -> ActaFfccParser.parsear(new byte[0])).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unTipoDeGolDesconocidoSeAvisa() {
        String html = """
                <script>window.__FFCV_BOOTSTRAP_JSON = {"codacta":"1","fecha":"01-01-2027","hora":"10:00",
                "equipo_local":"A","equipo_visitante":"Mutxamel C.F.","goles_local":"0","goles_visitante":"1",
                "jugadores_equipo_visitante":[{"codjugador":"5","dorsal":"9","nombre_jugador":"PEREZ, ANA","titular":"1"}],
                "goles_equipo_visitante":[{"codjugador":"5","nombre_jugador":"PEREZ, ANA","minuto":"10","tipo_gol":"102"}]};
                </script>""";

        ActaFfcv desconocido = ActaFfccParser.parsear(html.getBytes(StandardCharsets.UTF_8));

        assertThat(desconocido.visitante().goleadores()).singleElement()
                .satisfies(g -> assertThat(g.tipoDesconocido()).isTrue());
        assertThat(desconocido.avisos()).anyMatch(a -> a.contains("Tipo de gol desconocido"));
    }

    @Test
    void unaTarjetaQueNoCuadraConLasAmonestacionesSeAvisa() {
        String html = """
                <script>window.__FFCV_BOOTSTRAP_JSON = {"codacta":"1","fecha":"01-01-2027","hora":"10:00",
                "equipo_local":"A","equipo_visitante":"Mutxamel C.F.","goles_local":"0","goles_visitante":"0",
                "jugadores_equipo_visitante":[{"codjugador":"5","dorsal":"9","nombre_jugador":"PEREZ, ANA","titular":"1"}],
                "tarjetas_equipo_visitante":[{"codigo_tipo_amonestacion":"100","codjugador":"5","segunda_amarilla":"0","minuto":"10"}],
                "amonestaciones_jugadores_visitante":[]};
                </script>""";

        ActaFfcv a = ActaFfccParser.parsear(html.getBytes(StandardCharsets.UTF_8));

        assertThat(a.avisos()).anyMatch(x -> x.contains("no cuadran"));
    }
}
