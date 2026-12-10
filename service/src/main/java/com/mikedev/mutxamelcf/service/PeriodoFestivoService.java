package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;
import java.util.List;

import com.mikedev.mutxamelcf.model.FestivoEnRango;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;

/**
 * Periodos festivos (Navidad, Semana Santa…): en esas fechas el horario semanal no genera entrenamientos (docs/periodos-festivos.md).
 * Crear, editar y borrar solo lo hacen coordinadores y ADMIN_APP (la app, con {@code usuarioAppId}) o un usuario del panel
 * (con {@code usuarioPanel}, que ya pasó la seguridad web).
 */
public interface PeriodoFestivoService {

    /** Los de la temporada, por fecha; {@code temporadaId} nulo: la activa. */
    List<PeriodoFestivoResponse> listar(Long temporadaId);

    PeriodoFestivoResponse obtener(Long id);

    /**
     * Crea el periodo y quita los entrenamientos generados por horario que caigan en él: borra los que no tienen
     * actividad, cancela con "Festivo: nombre" los que sí, nunca toca los sueltos, y avisa una vez por equipo si alguno era
     * en los próximos 7 días.
     */
    PeriodoFestivoOperacionResponse crear(Long usuarioAppId, String usuarioPanel, PeriodoFestivoRequest request);

    /** Las fechas que entran se tratan como al crear; las que salen, como al borrar. */
    PeriodoFestivoOperacionResponse actualizar(Long usuarioAppId, String usuarioPanel, Long id,
            PeriodoFestivoRequest request);

    /** Borra el periodo y vuelve a generar los entrenamientos de las fechas que quedan libres. */
    PeriodoFestivoOperacionResponse eliminar(Long usuarioAppId, String usuarioPanel, Long id);

    /**
     * Los periodos de la temporada anterior a la indicada (nulo: la activa) con las fechas movidas un año, para revisarlos:
     * no se guardan (sin id).
     */
    List<PeriodoFestivoResponse> proponerDeTemporadaAnterior(Long temporadaId);

    /** Solo coordinadores y ADMIN_APP gestionan los periodos festivos desde la app. */
    boolean puedeGestionar(Long usuarioAppId);

    /** Las categorías en el orden del club, para el formulario. */
    List<String> categorias();

    /** Los festivos que afectan a ese equipo y tocan el rango (para pintarlos en el calendario). */
    List<FestivoEnRango> festivosDeEquipo(Long equipoId, LocalDate desde, LocalDate hasta);

    /** El nombre del festivo que afecta a ese equipo ese día, o null si no es festivo. */
    String nombreFestivo(Long equipoId, LocalDate fecha);
}
