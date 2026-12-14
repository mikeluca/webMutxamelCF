package com.mikedev.mutxamelcf.serviceimpl;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mikedev.mutxamelcf.model.ActaFfcv;
import com.mikedev.mutxamelcf.model.ActaFfcv.CambioActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.GolActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.JugadorActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.LadoActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TarjetaActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TipoTarjeta;

/**
 * Lee el acta de la página "Ficha de partido" de ffcv.es guardada desde el navegador. Todo el acta va en un JSON dentro
 * de un script ({@code window.__FFCV_BOOTSTRAP_JSON = {...};}): se extrae y se parsea con Jackson. El HTML visible
 * (la cronología) no se usa y las fotos en base64 del JSON no se leen. Solo procesa el archivo que se le da: nunca
 * descarga nada.
 */
public final class ActaFfccParser {

    private static final String MARCA = "window.__FFCV_BOOTSTRAP_JSON";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter FECHA_FFCV = DateTimeFormatter.ofPattern("dd-MM-uuuu");

    private ActaFfccParser() {
    }

    /** @throws IllegalArgumentException si el archivo no es el acta de un partido (con un mensaje para quien sube) */
    public static ActaFfcv parsear(byte[] archivo) {

        if (archivo == null || archivo.length == 0) {
            throw new IllegalArgumentException("El archivo está vacío");
        }

        JsonNode raiz = extraerJson(new String(archivo, StandardCharsets.UTF_8));

        if (raiz == null || !raiz.isObject() || texto(raiz, "codacta").isBlank()) {
            throw new IllegalArgumentException(
                    "El archivo no es la página «Ficha de partido» de la FFCV (no se encuentra el acta). "
                            + "Guarda la página con «Página web, solo HTML».");
        }

        List<String> avisos = new ArrayList<>();

        long codacta;
        LocalDate fecha;

        try {
            codacta = Long.parseLong(texto(raiz, "codacta").trim());
            fecha = LocalDate.parse(texto(raiz, "fecha").trim(), FECHA_FFCV);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("El acta no trae un código o una fecha válidos");
        }

        LadoActa local = lado(raiz, "local", avisos);
        LadoActa visitante = lado(raiz, "visitante", avisos);

        return new ActaFfcv(
                codacta,
                texto(raiz, "nombre_competicion").trim(),
                texto(raiz, "nombre_grupo").trim(),
                entero(raiz, "jornada"),
                fecha.toString(),
                texto(raiz, "hora").trim(),
                texto(raiz, "campo").trim(),
                "1".equals(texto(raiz, "acta_cerrada").trim()),
                "1".equals(texto(raiz, "suspendido").trim()),
                local,
                visitante,
                avisos);
    }

    // ------------------------------------------------------------------

    private static JsonNode extraerJson(String html) {

        int marca = html.indexOf(MARCA);

        while (marca >= 0) {

            int igual = html.indexOf('=', marca + MARCA.length());
            int llave = igual < 0 ? -1 : html.indexOf('{', igual);

            // Solo la asignación (la marca también sale en otros usos, sin '=' seguido de '{').
            if (igual >= 0 && llave >= 0 && html.substring(igual + 1, llave).isBlank()) {

                try {
                    return MAPPER.readTree(html.substring(llave));
                } catch (Exception e) {
                    return null;
                }
            }

            marca = html.indexOf(MARCA, marca + MARCA.length());
        }

        return null;
    }

    private static LadoActa lado(JsonNode raiz, String lado, List<String> avisos) {

        String equipo = texto(raiz, "equipo_" + lado).trim();
        int goles = Math.max(0, entero(raiz, "goles_" + lado) == null ? 0 : entero(raiz, "goles_" + lado));

        List<JugadorActa> jugadores = new ArrayList<>();
        Map<Long, JugadorActa> porCodigo = new HashMap<>();

        for (JsonNode j : lista(raiz, "jugadores_equipo_" + lado)) {

            Long codigo = largo(j, "codjugador");

            if (codigo == null) {
                continue;
            }

            JugadorActa jugador = new JugadorActa(codigo, entero(j, "dorsal"), texto(j, "nombre_jugador").trim(),
                    "1".equals(texto(j, "titular")), "1".equals(texto(j, "suplente")),
                    "1".equals(texto(j, "capitan")), "1".equals(texto(j, "portero")), texto(j, "posicion").trim());

            jugadores.add(jugador);
            porCodigo.put(codigo, jugador);
        }

        List<GolActa> goleadores = new ArrayList<>();

        for (JsonNode g : lista(raiz, "goles_equipo_" + lado)) {

            Integer tipo = entero(g, "tipo_gol");
            int codigoTipo = tipo == null ? -1 : tipo;
            boolean conocido = codigoTipo == ActaFfcv.GOL || codigoTipo == ActaFfcv.GOL_PENALTI;
            Long codigo = largo(g, "codjugador");
            Integer minuto = entero(g, "minuto");

            if (codigo == null || minuto == null) {
                avisos.add("Hay un gol de " + equipo + " sin jugador o sin minuto: se ignora");
                continue;
            }

            goleadores.add(new GolActa(codigo, texto(g, "nombre_jugador").trim(), minuto, codigoTipo,
                    codigoTipo == ActaFfcv.GOL_PENALTI, !conocido));

            if (!conocido) {
                avisos.add("Tipo de gol desconocido (" + texto(g, "tipo_gol") + ") de "
                        + texto(g, "nombre_jugador").trim() + " en el minuto " + minuto + " (" + equipo
                        + "): revísalo");
            }
        }

        if (goleadores.size() != goles) {
            avisos.add("El marcador de " + equipo + " es " + goles + " pero el acta lista " + goleadores.size()
                    + " goles");
        }

        List<CambioActa> cambios = new ArrayList<>();

        for (JsonNode c : lista(raiz, "sustituciones_equipo_" + lado)) {

            Long entra = largo(c, "codjugador_entra");
            Long sale = largo(c, "codjugador_sale");
            Integer minuto = entero(c, "minuto");

            if (entra == null || sale == null || minuto == null) {
                avisos.add("Hay un cambio de " + equipo + " incompleto: se ignora");
                continue;
            }

            cambios.add(new CambioActa(minuto, entra, entero(c, "entradorsal"), texto(c, "nombre_jugador_entra").trim(),
                    sale, entero(c, "saledorsal"), texto(c, "nombre_jugador_sale").trim()));
        }

        // Adicional de cada tarjeta: sale de amonestaciones_* y expulsiones_* (por dorsal y minuto).
        Map<String, Integer> adicionales = new HashMap<>();
        List<String> amonestaciones = new ArrayList<>();
        List<String> expulsiones = new ArrayList<>();

        for (JsonNode a : lista(raiz, "amonestaciones_jugadores_" + lado)) {
            String clave = clave(entero(a, "dorsal"), entero(a, "minuto"));
            amonestaciones.add(clave);
            adicionales.putIfAbsent(clave, entero(a, "adicional"));
        }

        for (JsonNode e : lista(raiz, "expulsiones_jugadores_" + lado)) {
            String clave = clave(entero(e, "dorsal"), entero(e, "minuto"));
            expulsiones.add(clave);
            adicionales.putIfAbsent(clave, entero(e, "adicional"));
        }

        // tarjetas_equipo_* incluye a los técnicos: solo cuentan las de quien está en jugadores_equipo_*.
        List<TarjetaActa> tarjetas = new ArrayList<>();
        List<String> esperadasAmonestaciones = new ArrayList<>();
        List<String> esperadasExpulsiones = new ArrayList<>();

        for (JsonNode t : lista(raiz, "tarjetas_equipo_" + lado)) {

            Long codigo = largo(t, "codjugador");
            JugadorActa jugador = codigo == null ? null : porCodigo.get(codigo);
            Integer minuto = entero(t, "minuto");

            if (jugador == null || minuto == null) {
                continue;
            }

            Integer tipoCodigo = entero(t, "codigo_tipo_amonestacion");
            TipoTarjeta tipo;

            if (tipoCodigo != null && tipoCodigo == 101) {
                tipo = TipoTarjeta.ROJA;
            } else if ("1".equals(texto(t, "segunda_amarilla").trim())) {
                tipo = TipoTarjeta.SEGUNDA_AMARILLA;
            } else if (tipoCodigo != null && tipoCodigo == 100) {
                tipo = TipoTarjeta.AMARILLA;
            } else {
                avisos.add("Tarjeta de tipo desconocido (" + texto(t, "codigo_tipo_amonestacion") + ") de "
                        + jugador.nombre() + " en el minuto " + minuto + " (" + equipo + "): se ignora");
                continue;
            }

            String clave = clave(jugador.dorsal(), minuto);

            tarjetas.add(new TarjetaActa(jugador.codigo(), jugador.nombre(), jugador.dorsal(), minuto,
                    adicionales.get(clave), tipo));

            if (tipo != TipoTarjeta.ROJA) {
                esperadasAmonestaciones.add(clave);
            }

            if (tipo != TipoTarjeta.AMARILLA) {
                esperadasExpulsiones.add(clave);
            }
        }

        if (!mismos(esperadasAmonestaciones, amonestaciones) || !mismos(esperadasExpulsiones, expulsiones)) {
            avisos.add("Las tarjetas de " + equipo + " no cuadran con las amonestaciones y expulsiones del acta: "
                    + "revísalas");
        }

        for (TarjetaActa t : tarjetas) {

            if (t.tipo() == TipoTarjeta.SEGUNDA_AMARILLA && tarjetas.stream().noneMatch(otra -> otra != t
                    && otra.codigo() == t.codigo() && otra.tipo() == TipoTarjeta.AMARILLA)) {
                avisos.add("Segunda amarilla de " + t.nombre() + " (" + equipo + ") sin primera amarilla en el acta");
            }
        }

        return new LadoActa(equipo, goles, jugadores, goleadores, cambios, tarjetas);
    }

    private static String clave(Integer dorsal, Integer minuto) {
        return dorsal + "@" + minuto;
    }

    private static boolean mismos(List<String> a, List<String> b) {

        Map<String, Integer> contar = new TreeMap<>();
        a.forEach(c -> contar.merge(c, 1, Integer::sum));
        b.forEach(c -> contar.merge(c, -1, Integer::sum));

        Set<Integer> valores = new HashSet<>(contar.values());

        return valores.isEmpty() || (valores.size() == 1 && valores.contains(0));
    }

    private static List<JsonNode> lista(JsonNode nodo, String campo) {

        JsonNode valor = nodo.get(campo);
        List<JsonNode> resultado = new ArrayList<>();

        if (valor != null && valor.isArray()) {
            valor.forEach(resultado::add);
        }

        return resultado;
    }

    private static String texto(JsonNode nodo, String campo) {

        JsonNode valor = nodo.get(campo);

        return valor == null || valor.isNull() ? "" : valor.asText("");
    }

    private static Integer entero(JsonNode nodo, String campo) {

        String texto = texto(nodo, campo).trim();

        if (texto.isEmpty()) {
            return null;
        }

        try {
            return Integer.valueOf(texto);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long largo(JsonNode nodo, String campo) {

        String texto = texto(nodo, campo).trim();

        if (texto.isEmpty()) {
            return null;
        }

        try {
            return Long.valueOf(texto);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
