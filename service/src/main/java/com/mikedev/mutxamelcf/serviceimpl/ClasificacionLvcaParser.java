package com.mikedev.mutxamelcf.serviceimpl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import com.mikedev.mutxamelcf.model.FilaClasificacionVeteranos;

/**
 * Lee la página de clasificación de la LVCA (https://ligaveteranosalicante.es) guardada desde el navegador ("Guardar
 * como… → Página web"). La sube siempre una persona: este código no descarga nunca la página. Entiende los dos formatos
 * que ha tenido la web; se detecta por la presencia de {@code table.lvca-standings} (nuevo) o de {@code ul.nav-tabs} con
 * {@code table.scoretable-tbl} (antiguo).
 *
 * <p>
 * <b>Formato nuevo</b> (todo dentro de {@code div.lvca-app[data-vista="clasificacion"]}): un selector con los botones
 * {@code button[data-c="liga"]} y {@code button[data-c="copa"]}, y un {@code div.lvca-panel} por clasificación, cada uno
 * con {@code div.lvca-panel-head} ({@code <h2>} con el nombre y {@code span.lvca-note} con "Tras la jornada N" o "Aún sin
 * partidos") y una {@code table.lvca-standings}. <b>La página guardada solo trae los paneles de la competición activa al
 * guardar</b> (el resto lo pinta el JavaScript de la web): la Liga es un panel suelto; la Copa son cuatro paneles dentro
 * de {@code div.lvca-copa-grid}, cuyo {@code <h2>} es solo "Grupo A"… "Grupo D" (ver {@link #nombreCompeticion}). Para
 * importar las dos hay que guardar la página dos veces. Las columnas se buscan por el texto de {@code thead th} (POS,
 * EQUIPO, PJ, PG, PE, PP, GF, GC, DIF, PTS), no por posición, así que da igual que la web las reordene o añada otras
 * ("Últimos 5", que se ignora). El equipo es el {@code <span>} de {@code span.team-in} (el escudo se ignora) y PTS puede
 * venir dentro de {@code span.pts}.
 *
 * <p>
 * <b>Formato antiguo</b> ({@code /scoretable/}): las pestañas {@code ul.nav-tabs} llevan, cada una, un
 * {@code <a href="…#id">} con el nombre de la competición ("Liga Veteranos Ciudad de Alicante", "Copa grupo A"...); cada
 * pestaña tiene su {@code div.tab-pane} con ese id y una {@code table.scoretable-tbl}. La primera fila
 * ({@code tr.scoretable-head}) es la cabecera y las demás llevan POS, EQUIPO (en {@code span.scoretable-teamname}), PJ,
 * PG, PE, PP, GF, GC, DIF y PTS, por posición. No da la jornada.
 */
final class ClasificacionLvcaParser {

    static final String NO_ES_LA_PAGINA = "No parece la clasificación de la Liga Veteranos Ciudad de Alicante";

    private static final Pattern JORNADA = Pattern.compile("jornada\\s+(\\d+)", Pattern.CASE_INSENSITIVE);

    /** Las columnas obligatorias del formato nuevo, tal como se buscan en la cabecera (en mayúsculas). */
    private static final List<String> COLUMNAS = List.of("POS", "EQUIPO", "PJ", "PG", "PE", "PP", "GF", "GC", "DIF", "PTS");

    /**
     * Una competición leída de la página.
     *
     * @param jornada la que dice la página ("Tras la jornada 8"), o null si no la da (formato antiguo, o "Aún sin
     *                partidos"): entonces la importación usa el máximo de PJ
     */
    record Competicion(String nombre, List<FilaClasificacionVeteranos> filas, Integer jornada) {

        Competicion(String nombre, List<FilaClasificacionVeteranos> filas) {
            this(nombre, filas, null);
        }
    }

    private ClasificacionLvcaParser() {
    }

    /**
     * Todas las competiciones de la página en las que aparece el Mutxamel, en el orden de la página. Las demás tablas se
     * ignoran (ni siquiera se validan).
     *
     * @throws IllegalArgumentException si el archivo no es esa página, o si una tabla del Mutxamel está incompleta
     *                                  (falta una columna o un número, o hay menos de 2 equipos)
     */
    static List<Competicion> parsear(byte[] archivo) {

        if (archivo == null || archivo.length == 0) {
            throw new IllegalArgumentException(NO_ES_LA_PAGINA);
        }

        Document pagina = Jsoup.parse(new String(archivo, StandardCharsets.UTF_8));

        if (!pagina.select("table.lvca-standings").isEmpty()) {
            return parsearNuevo(pagina);
        }

        if (!pagina.select("ul.nav-tabs").isEmpty() && !pagina.select("table.scoretable-tbl").isEmpty()) {
            return parsearAntiguo(pagina);
        }

        throw new IllegalArgumentException(NO_ES_LA_PAGINA);
    }

    /** El nombre del equipo, sin acentos, puntos ni espacios de más y en mayúsculas, empieza por MUTXAMEL. */
    static boolean esMutxamel(String equipo) {
        return NombreClub.normalizar(equipo).startsWith("MUTXAMEL");
    }

    /**
     * El nombre con el que se guarda una competición del formato nuevo (COMPETICION en CLASIFICACIONES). Es la única regla
     * de nombres: si la web vuelve a cambiar los títulos, se cambia aquí.
     *
     * <ul>
     * <li>Copa: el {@code <h2>} de cada grupo es solo "Grupo C", pero la competición se guarda como "Copa grupo C" (el
     * nombre de la pestaña antigua, el que muestran la app y la web): "Copa " + el título con la primera letra en
     * minúscula. Si el título ya empieza por "Copa", se deja tal cual.
     * <li>Liga: el título tal cual ("Liga Veteranos Ciudad de Alicante", el nombre de la pestaña antigua).
     * </ul>
     *
     * @param titulo el texto del {@code <h2>} del panel, con los espacios normalizados
     * @param esCopa el panel es de la Copa (está dentro de {@code div.lvca-copa-grid} o el botón activo es la Copa)
     */
    static String nombreCompeticion(String titulo, boolean esCopa) {

        String nombre = espacios(titulo);

        if (!esCopa || nombre.isEmpty() || nombre.toLowerCase().startsWith("copa")) {
            return nombre;
        }

        return "Copa " + Character.toLowerCase(nombre.charAt(0)) + nombre.substring(1);
    }

    // ------------------------------------------------------------------ formato nuevo

    private static List<Competicion> parsearNuevo(Document pagina) {

        Element botonActivo = pagina.selectFirst("button.is-on");
        boolean copaActiva = botonActivo != null && "copa".equalsIgnoreCase(botonActivo.attr("data-c"));

        List<Competicion> encontradas = new ArrayList<>();
        int tablasLeidas = 0;

        for (Element panel : pagina.select("div.lvca-panel")) {

            Element tabla = panel.selectFirst("table.lvca-standings");

            if (tabla == null) {
                continue;
            }

            tablasLeidas++;

            // Solo se lee en serio la tabla en la que aparece el Mutxamel: antes de validar nada, se mira si está.
            if (tabla.select("td.team").stream().noneMatch(td -> esMutxamel(equipoNuevo(td)))) {
                continue;
            }

            boolean esCopa = copaActiva || panel.parents().stream().anyMatch(p -> p.hasClass("lvca-copa-grid"));

            Element h2 = panel.selectFirst("h2");
            String titulo = h2 == null ? "" : espacios(h2.text());
            String nombre;

            if (!titulo.isEmpty()) {
                nombre = nombreCompeticion(titulo, esCopa);
            } else {
                // Sin título: el texto del botón activo, sin el emoji.
                nombre = botonActivo == null ? "" : espacios(botonActivo.text().replaceAll("[^\\p{L}\\p{N} ]", ""));
            }

            if (nombre.isEmpty()) {
                throw new IllegalArgumentException(NO_ES_LA_PAGINA + ": una tabla no tiene nombre de competición");
            }

            encontradas.add(new Competicion(nombre, leerTablaNueva(nombre, tabla), jornada(panel)));
        }

        if (tablasLeidas == 0) {
            throw new IllegalArgumentException(NO_ES_LA_PAGINA);
        }

        return encontradas;
    }

    private static Integer jornada(Element panel) {

        Element nota = panel.selectFirst("span.lvca-note");

        if (nota == null) {
            return null;
        }

        Matcher m = JORNADA.matcher(espacios(nota.text()));

        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static List<FilaClasificacionVeteranos> leerTablaNueva(String competicion, Element tabla) {

        // Posición de cada columna obligatoria según el texto de la cabecera.
        Elements cabecera = tabla.select("thead th");
        int[] indice = new int[COLUMNAS.size()];

        for (int i = 0; i < COLUMNAS.size(); i++) {

            indice[i] = -1;

            for (int j = 0; j < cabecera.size(); j++) {
                if (espacios(cabecera.get(j).text()).equalsIgnoreCase(COLUMNAS.get(i))) {
                    indice[i] = j;
                    break;
                }
            }

            if (indice[i] < 0) {
                throw new IllegalArgumentException(NO_ES_LA_PAGINA + ": la tabla de «" + competicion
                        + "» está incompleta (falta la columna " + COLUMNAS.get(i) + ")");
            }
        }

        List<FilaClasificacionVeteranos> filas = new ArrayList<>();
        int numeroFila = 0;

        for (Element tr : tabla.select("tbody tr")) {

            Elements celdas = tr.children().select("td");

            if (celdas.isEmpty()) {
                continue;
            }

            numeroFila++;

            int maximo = 0;

            for (int i : indice) {
                maximo = Math.max(maximo, i);
            }

            Element celdaEquipo = celdas.size() > indice[1] ? celdas.get(indice[1]) : null;
            String equipo = celdaEquipo == null ? "" : equipoNuevo(celdaEquipo);

            if (celdas.size() <= maximo || equipo.isEmpty()) {
                throw incompleta(competicion, numeroFila, "faltan columnas");
            }

            filas.add(new FilaClasificacionVeteranos(
                    numero(celdas.get(indice[0]), competicion, numeroFila, "POS"),
                    equipo,
                    numero(celdas.get(indice[2]), competicion, numeroFila, "PJ"),
                    numero(celdas.get(indice[3]), competicion, numeroFila, "PG"),
                    numero(celdas.get(indice[4]), competicion, numeroFila, "PE"),
                    numero(celdas.get(indice[5]), competicion, numeroFila, "PP"),
                    numero(celdas.get(indice[6]), competicion, numeroFila, "GF"),
                    numero(celdas.get(indice[7]), competicion, numeroFila, "GC"),
                    numero(celdas.get(indice[8]), competicion, numeroFila, "DIF"),
                    numero(celdas.get(indice[9]), competicion, numeroFila, "PTS"),
                    esMutxamel(equipo)));
        }

        comprobarMinimo(competicion, filas);

        return filas;
    }

    /** El texto del {@code <span>} dentro de {@code span.team-in} o, si no está, el de la celda (el escudo no tiene). */
    private static String equipoNuevo(Element celda) {

        Element interior = celda.selectFirst("span.team-in > span");

        return espacios(interior != null ? interior.text() : celda.text());
    }

    // ------------------------------------------------------------------ formato antiguo

    private static List<Competicion> parsearAntiguo(Document pagina) {

        Elements pestanas = pagina.select("ul.nav-tabs a[href]");

        List<Competicion> encontradas = new ArrayList<>();
        int tablasLeidas = 0;

        for (Element pestana : pestanas) {

            String href = pestana.attr("href");
            int almohadilla = href.lastIndexOf('#');
            String nombre = espacios(pestana.text());

            if (almohadilla < 0 || almohadilla == href.length() - 1 || nombre.isEmpty()) {
                continue;
            }

            Element panel = pagina.getElementById(href.substring(almohadilla + 1));
            Element tabla = panel == null ? null : panel.selectFirst("table.scoretable-tbl");

            if (tabla == null) {
                continue;
            }

            tablasLeidas++;

            // Solo se lee en serio la tabla en la que aparece el Mutxamel: antes de validar nada, se mira si está.
            if (tabla.select("span.scoretable-teamname").stream().noneMatch(s -> esMutxamel(s.text()))) {
                continue;
            }

            encontradas.add(new Competicion(nombre, leerTablaAntigua(nombre, tabla)));
        }

        if (tablasLeidas == 0) {
            throw new IllegalArgumentException(NO_ES_LA_PAGINA);
        }

        return encontradas;
    }

    private static List<FilaClasificacionVeteranos> leerTablaAntigua(String competicion, Element tabla) {

        List<FilaClasificacionVeteranos> filas = new ArrayList<>();
        int numeroFila = 0;

        for (Element tr : tabla.select("tr")) {

            if (tr.hasClass("scoretable-head") || tr.select("th").size() > 0 && tr.select("td").isEmpty()) {
                continue;
            }

            Elements celdas = tr.children().select("td");

            if (celdas.isEmpty()) {
                continue;
            }

            numeroFila++;

            Element nombre = tr.selectFirst("span.scoretable-teamname");

            if (celdas.size() < 10 || nombre == null || espacios(nombre.text()).isEmpty()) {
                throw incompleta(competicion, numeroFila, "faltan columnas");
            }

            String equipo = espacios(nombre.text());

            filas.add(new FilaClasificacionVeteranos(
                    numero(celdas.get(0), competicion, numeroFila, "POS"),
                    equipo,
                    numero(celdas.get(2), competicion, numeroFila, "PJ"),
                    numero(celdas.get(3), competicion, numeroFila, "PG"),
                    numero(celdas.get(4), competicion, numeroFila, "PE"),
                    numero(celdas.get(5), competicion, numeroFila, "PP"),
                    numero(celdas.get(6), competicion, numeroFila, "GF"),
                    numero(celdas.get(7), competicion, numeroFila, "GC"),
                    numero(celdas.get(8), competicion, numeroFila, "DIF"),
                    numero(celdas.get(9), competicion, numeroFila, "PTS"),
                    esMutxamel(equipo)));
        }

        comprobarMinimo(competicion, filas);

        return filas;
    }

    // ------------------------------------------------------------------ comunes

    private static void comprobarMinimo(String competicion, List<FilaClasificacionVeteranos> filas) {

        if (filas.size() < 2) {
            throw new IllegalArgumentException(NO_ES_LA_PAGINA + ": la tabla de «" + competicion
                    + "» tiene menos de 2 equipos");
        }
    }

    private static int numero(Element celda, String competicion, int fila, String columna) {

        // El menos de la diferencia de goles puede venir como guion tipográfico.
        String texto = celda.text().replace('−', '-').replace('–', '-').replaceAll("\\s+", "").trim();

        try {
            return Integer.parseInt(texto.startsWith("+") ? texto.substring(1) : texto);
        } catch (NumberFormatException e) {
            throw incompleta(competicion, fila, "falta o no es un número el dato " + columna);
        }
    }

    private static IllegalArgumentException incompleta(String competicion, int fila, String motivo) {
        return new IllegalArgumentException(
                NO_ES_LA_PAGINA + ": la tabla de «" + competicion + "» está incompleta (fila " + fila + ": " + motivo + ")");
    }

    private static String espacios(String texto) {
        return texto == null ? "" : texto.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
    }
}
