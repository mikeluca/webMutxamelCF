package com.mikedev.mutxamelcf.model;

import java.util.Map;

/**
 * Lo que el panel manda al confirmar (o al elegir otro partido).
 *
 * @param acta      la que devolvió la vista previa
 * @param partidoId el partido elegido; null para buscarlo por fecha y jornada
 * @param jugadores para cada jugador de nuestro lado del acta (clave: su código de la FFCV) el jugador de la base de
 *                  datos, o null si no está en ella. Un jugador sin clave está sin decidir y no se puede confirmar.
 */
public record ConfirmarActaRequest(ActaFfcv acta, Long partidoId, Map<String, Long> jugadores) {
}
