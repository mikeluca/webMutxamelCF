package com.mikedev.mutxamelcf.dao;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.mikedev.mutxamelcf.model.Partido;

public interface PartidoDao {

    Partido crear(Partido partido);

    void actualizar(Partido partido);

    Partido obtenerPorId(Long id);

    List<Partido> obtenerPorEquipo(Long equipoId);

    List<Partido> obtenerUltimosPorEquipo(Long equipoId, int limite);

    /**
     * Los últimos partidos del equipo con resultado (goles a favor y en contra informados; sin cancelados, de
     * cualquier tipo) cuyo día es anterior o igual a {@code hasta}, del más reciente al más antiguo.
     */
    List<Partido> obtenerUltimosConResultado(Long equipoId, LocalDate hasta, int limite);

    /**
     * Partidos de un equipo que todavía no tienen una convocatoria
     * asociada (para el selector de "crear convocatoria a partir de un
     * partido"), ordenados por fecha ascendente (los próximos primero).
     *
     * @param equipoId          equipo cuyos partidos se listan.
     * @param incluirPartidoId  id de un partido a incluir en el listado
     *                          aunque ya tenga convocatoria (usado al
     *                          editar una convocatoria existente, para
     *                          que el partido ya vinculado siga siendo
     *                          seleccionable); puede ser {@code null}.
     */
    List<Partido> obtenerPartidosSinConvocatoria(Long equipoId, Long incluirPartidoId);

    Partido obtenerMasRelevantePorEquipoNombre(String equipoNombre, String categoria);

    Partido obtenerMasRelevantePorEquipo(Long equipoId);

    /**
     * Partidos de un equipo cuya fecha (DIA) cae dentro del rango
     * indicado (ambos extremos incluidos), usado por el endpoint
     * combinado de calendario. Incluye partidos cancelados: el
     * consumidor decide cómo mostrarlos a partir del campo cancelado.
     */
    List<Partido> obtenerPorEquipoYRangoFechas(Long equipoId, LocalDate desde, LocalDate hasta);

    /**
     * Todos los partidos (de cualquier equipo) cuya fecha cae en el rango
     * indicado, ambos extremos incluidos. Usado por el importador FFCV.
     */
    List<Partido> obtenerPorRangoFechas(LocalDate desde, LocalDate hasta);

    /**
     * Actualiza solo rival, hora, campo y jornada de un partido de origen
     * FFCV. Nunca toca resultado, goles ni cancelación.
     */
    void actualizarDatosFfcv(Partido partido);

    /** Enlaza el partido con su club rival (CLUB_RIVAL_ID); null lo desenlaza. */
    void actualizarClubRival(Long partidoId, Long clubRivalId);

    /**
     * Partidos con rival y sin club rival enlazado, de cualquier equipo, cuyo día es anterior o igual a {@code hasta}
     * (sin día también entran; {@code hasta} null no filtra por día). Para "Generar clubes".
     */
    List<Partido> obtenerSinClubRival(LocalDate hasta);

    /** Los partidos de rival retirado (su nombre lleva "retirado"/"retirada") que ya tienen club, hasta esa fecha. */
    List<Partido> obtenerRivalRetiradoConClub(LocalDate hasta);

    /**
     * Marca FECHA_IMPORTACION = ahora en esos partidos de origen FFCV (los que procesa
     * la confirmación del importador, hayan cambiado o no). FECHA_ACTUALIZACION no se
     * toca: significa solo "editado a mano".
     */
    void marcarFechaImportacion(java.util.Collection<Long> ids);

    /**
     * Borra el partido con todo lo que cuelga de él, en una sola transacción y en este orden:
     * PARTIDO_LIVE_EVENTOS, PARTIDO_ALINEACION, PARTIDO_ESTADISTICAS_JUGADOR, JUSTIFICACIONES_FALTA_PARTIDO,
     * CONVOCATORIA_JUGADOR de su convocatoria, CONVOCATORIAS y PARTIDOS. Las claves ajenas no tienen ON DELETE
     * CASCADE: se borra desde aquí. Si un paso falla no queda nada borrado.
     */
    void eliminar(Long id);

    /** Cuánto se borraría con {@link #eliminar(Long)}: nada se modifica. */
    com.mikedev.mutxamelcf.model.ResumenBorradoPartido resumenBorrado(Long partidoId);

    /**
     * Marca un partido como cancelado (CANCELADO = 1), sin borrarlo, para
     * conservar su histórico y la convocatoria que pudiera tener asociada.
     */
    void cancelar(Long id);

    /**
     * Partidos no cancelados cuyo inicio (DIA + HORA válida, o DIA a
     * medianoche) está entre {@code desde} y {@code hasta}, sin resultado
     * por ninguna vía (ni goles ni texto de resultado) y sin recordatorio
     * enviado (AVISO_RESULTADO_ENVIADO = 0).
     * Usado por RecordatorioResultadoPartidoScheduler.
     */
    List<Partido> obtenerPendientesDeAvisoResultado(LocalDateTime desde, LocalDateTime hasta);

    /**
     * Marca como avisados (sin enviar nada) los partidos sin resultado cuyo
     * inicio es anterior a {@code limite}, para que una importación o un
     * alta tardía no dispare avisos de hace semanas.
     *
     * @return filas afectadas
     */
    int marcarAvisosAntiguosComoEnviados(LocalDateTime limite);

    /**
     * Marca que ya se ha enviado el recordatorio de resultado pendiente
     * para este partido (AVISO_RESULTADO_ENVIADO = 1), para que no se
     * vuelva a enviar.
     */
    void marcarAvisoResultadoEnviado(Long id);

    /**
     * Pone AVISO_RESULTADO_ENVIADO a 1 o a 0 (para devolver el partido a como
     * estaba al deshacer el final de un directo).
     */
    void actualizarAvisoResultadoEnviado(Long id, boolean enviado);

    /**
     * Bloquea la fila del partido (SELECT ... FOR UPDATE) hasta el fin de la
     * transacción actual, para serializar los eventos del directo de un mismo
     * partido. Debe llamarse dentro de una transacción.
     */
    void bloquearPorId(Long id);

    /**
     * Marca el partido como suspendido (SUSPENDIDO = 1) con su motivo (puede ser null) y la fecha de la marca, y lo deja
     * sin goles ni resultado (un directo a medias los escribe en PARTIDOS). Los eventos del directo se conservan.
     */
    void suspender(Long id, String motivo, LocalDateTime fecha);

    /** Quita la suspension: SUSPENDIDO = 0 y motivo y fecha a NULL. */
    void quitarSuspension(Long id);

    /** Partidos FFCV suspendidos (no cancelados) con DIA entre las dos fechas (la temporada activa). */
    List<Partido> obtenerSuspendidosFfcv(LocalDate desde, LocalDate hasta);

}
