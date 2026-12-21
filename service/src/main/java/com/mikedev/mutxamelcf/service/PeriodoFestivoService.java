package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;
import java.util.List;

import com.mikedev.mutxamelcf.model.FestivoEnRango;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;

/**
 * Periodos festivos (Navidad, Semana Santa…): en esas fechas el horario semanal no genera entrenamientos (docs/periodos-festivos.md).
 * Crear, editar y borrar solo lo hacen coordinadores y ADMIN_APP (la app, con {@code usuarioAppId}) o un usuario del panel
 * (con {@code usuarioPanel}, que ya pasó la seguridad web).
 */
public interface PeriodoFestivoService {

    /**
     * Los de la temporada, por fecha; {@code temporadaId} nulo: la activa. Con {@code incluirSoloTema} falso salen solo los
     * festivos de verdad (la lista de Coordinación de la app: el servidor no sabe qué versión de app pregunta, y la 1.0.18
     * no debe ver como festivos los periodos «solo tema»).
     */
    List<PeriodoFestivoResponse> listar(Long temporadaId, boolean incluirSoloTema);

    /** Todos los de la temporada, también los «solo tema» (el panel). */
    default List<PeriodoFestivoResponse> listar(Long temporadaId) {
        return listar(temporadaId, true);
    }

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

    /**
     * El tema de arranque activo en esa fecha (periodo de todo el club con tema, de cualquier temporada; si se solapan, el de
     * inicio más reciente), o null. No usa la caché.
     */
    TemaArranqueActivo temaActivo(LocalDate fecha);

    /**
     * El tema de arranque activo hoy (Europe/Madrid), con una caché de unos minutos (hasta medianoche como máximo) que se
     * vacía al crear, editar o borrar un periodo. Null si no hay.
     */
    TemaArranqueActivo temaActivoHoy();

    /** El nombre del festivo que afecta a ese equipo ese día, o null si no es festivo. */
    String nombreFestivo(Long equipoId, LocalDate fecha);
}
