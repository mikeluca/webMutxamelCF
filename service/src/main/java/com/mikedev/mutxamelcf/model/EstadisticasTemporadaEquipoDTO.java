package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Estadísticas públicas de la temporada de un equipo (docs/estadisticas-publicas.md).
 *
 * @param minutosCompletos false si algún partido con alineación no tiene minutos fiables (sin eventos de directo o con
 *                         algún evento necesario sin minuto): entonces los minutos de la tabla son solo los de los
 *                         partidos con minutos conocidos y no hay líder de minutos
 */
public record EstadisticasTemporadaEquipoDTO(
        Resumen resumen,
        List<Racha> racha,
        Lideres lideres,
        List<JugadorFila> jugadores,
        boolean minutosCompletos) {

    /** posicion y puntos son los de la clasificación de la liga del equipo; null si no hay. */
    public record Resumen(int jugados, int ganados, int empatados, int perdidos, int golesFavor, int golesContra,
            Integer posicion, Integer puntos) {
    }

    /** Un partido que cuenta, en orden de fecha. resultado es "golesFavor-golesContra" (desde el punto de vista nuestro). */
    public record Racha(Long partidoId, Integer jornada, String rival, String resultado, int golesFavor,
            int golesContra, boolean esLocal, String letra, String tipo) {
    }

    public record Lideres(List<JugadorFila> goles, List<JugadorFila> minutos, List<JugadorFila> tarjetas) {
    }

    /**
     * @param fotoBase64 solo de mayores de edad (la misma regla que la ficha pública del partido)
     * @param menor true si es menor de edad hoy: sin foto y sin ficha individual
     * @param invitado true si es de otro equipo y jugó con este
     * @param minutos los de los partidos con minutos conocidos
     */
    public record JugadorFila(Long jugadorId, String nombre, Integer dorsal, String posicion, String fotoBase64,
            boolean menor, boolean invitado, int convocatorias, int titular, int suplente, int jugados, int minutos,
            int goles, int amarillas, int rojas) {
    }
}
