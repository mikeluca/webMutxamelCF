package com.mikedev.mutxamelcf.dao;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

/**
 * Lo que la importación del acta de la FFCV guarda en PARTIDOS y JUGADORES (sql/2026-12-15_acta_ffcv.sql). Va aparte de
 * {@link PartidoDao} y {@link JugadorDao} para no añadir columnas a las consultas que ya usan todos los demás.
 */
public interface ActaFfccDao {

    /** El partido que ya tiene ese acta (CODACTA_FFCV), o null. */
    Long partidoConCodacta(long codacta);

    /** El CODACTA_FFCV del partido, o null si no tiene acta importada. */
    Long codactaDelPartido(Long partidoId);

    /**
     * Deja el partido con el resultado del acta y su CODACTA_FFCV. No toca AVISO_RESULTADO_ENVIADO ni el usuario que
     * actualizó el partido (quien importa es una persona del panel, no una cuenta de la app).
     */
    void guardarActa(Long partidoId, int golesFavor, int golesContra, String resultado, long codacta,
            LocalDateTime fechaActa);

    /** Jugador (id) de cada código de la FFCV que ya está asignado; los códigos sin jugador no salen. */
    Map<Long, Long> jugadoresPorCodigo(Collection<Long> codigos);

    /** El CODIGO_FFCV del jugador, o null. */
    Long codigoDelJugador(Long jugadorId);

    /** Asigna el código al jugador. Falla con DuplicateKeyException si otro jugador ya lo tiene. */
    void asignarCodigoJugador(Long jugadorId, long codigo);
}
