package com.mikedev.mutxamelcf.serviceimpl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mikedev.mutxamelcf.model.PartidoEstadisticaJugador;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;

/**
 * Las estadísticas por jugador (goles y tarjetas) que salen de los eventos no anulados de un partido. Es la lógica con
 * la que el directo guarda las estadísticas al terminar el partido y con la que se recalculan al importar el acta de la
 * FFCV: una sola, para que las dos vías den lo mismo.
 */
final class EstadisticasDeEventos {

    private EstadisticasDeEventos() {
    }

    /**
     * @param porJugador estadística de cada jugador con algún gol o tarjeta, en orden de aparición
     * @param hayTarjetas si algún evento es una tarjeta de un jugador nuestro
     */
    record Resultado(Map<Long, PartidoEstadisticaJugador> porJugador, boolean hayTarjetas) {
    }

    /**
     * Cada gol suma un gol y cada amarilla una amarilla; una roja la marca. Una expulsión por doble amarilla es 1 roja
     * y 0 amarillas: sus dos amarillas no computan. Los goles de "Otro" y "p.p." (sin jugador) cuentan en el marcador
     * pero no aquí, ni las tarjetas del rival.
     */
    static Resultado calcular(Long partidoId, List<PartidoLiveEvento> eventos) {

        Map<Long, PartidoEstadisticaJugador> porJugador = new LinkedHashMap<>();

        Set<Long> dobles = TarjetasEventos.dobles(eventos);
        Map<Long, Integer> amarillasQueCuentan = TarjetasEventos.amarillasQueCuentan(eventos);
        boolean hayTarjetas = false;

        for (PartidoLiveEvento hecho : eventos) {

            if (hecho.getJugadorId() == null) {
                continue;
            }

            boolean gol = PartidoLiveEvento.GOL_FAVOR.equals(hecho.getTipo());
            boolean amarilla = PartidoLiveEvento.TARJETA_AMARILLA.equals(hecho.getTipo());
            boolean roja = PartidoLiveEvento.TARJETA_ROJA.equals(hecho.getTipo()) || dobles.contains(hecho.getId());

            if (!gol && !amarilla && !roja) {
                continue;
            }

            PartidoEstadisticaJugador estadistica = porJugador.computeIfAbsent(hecho.getJugadorId(), id -> {
                PartidoEstadisticaJugador nueva = new PartidoEstadisticaJugador();
                nueva.setPartidoId(partidoId);
                nueva.setJugadorId(id);
                nueva.setGoles(0);
                nueva.setAsistencias(0);
                nueva.setTarjetasAmarillas(0);
                nueva.setTarjetaRoja(false);
                return nueva;
            });

            if (gol) {
                estadistica.setGoles(estadistica.getGoles() + 1);
            }

            // Las amarillas de una doble amarilla no cuentan: ese jugador solo suma la roja.
            estadistica.setTarjetasAmarillas(amarillasQueCuentan.getOrDefault(hecho.getJugadorId(), 0));

            if (amarilla) {
                hayTarjetas = true;
            }

            if (roja) {
                estadistica.setTarjetaRoja(true);
                hayTarjetas = true;
            }
        }

        return new Resultado(porJugador, hayTarjetas);
    }
}
