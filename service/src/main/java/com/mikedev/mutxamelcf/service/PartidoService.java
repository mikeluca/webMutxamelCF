package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;
import java.util.List;

import com.mikedev.mutxamelcf.model.PartidoBorradoResumen;
import com.mikedev.mutxamelcf.model.PartidoDTO;
import com.mikedev.mutxamelcf.model.PartidoGuardarRequest;
import com.mikedev.mutxamelcf.model.ResultadoDTO;

public interface PartidoService {

	// App (JWT): con control de permisos vía EquipoGestionDao
	PartidoDTO crear(Long usuarioAppId, PartidoGuardarRequest request);

	PartidoDTO actualizar(Long usuarioAppId, Long partidoId, PartidoGuardarRequest request);

	// Admin web: ya autenticado por Spring Security en /admin/**
	PartidoDTO crearComoAdmin(PartidoGuardarRequest request);

	PartidoDTO actualizarComoAdmin(Long partidoId, PartidoGuardarRequest request);

	/**
	 * Marca el partido como suspendido (se jugara otro dia; no es lo mismo que cancelar). Mismo permiso que para poner el
	 * resultado. Ver {@link SuspensionPartidoService}.
	 */
	PartidoDTO suspender(Long usuarioAppId, Long partidoId, String motivo, boolean avisar);

	PartidoDTO quitarSuspension(Long usuarioAppId, Long partidoId);

	PartidoDTO suspenderComoAdmin(Long partidoId, String motivo, boolean avisar);

	PartidoDTO quitarSuspensionComoAdmin(Long partidoId);

	/**
	 * Borra desde la app un partido SIN datos (convocatoria, resultado, retransmisión, alineación, estadísticas):
	 * para cualquier rol. Con datos no borra nada y lanza IllegalStateException (409 en la API)
	 * ({@link #MENSAJE_PARTIDO_CON_DATOS}): el borrado en cascada es solo del panel ({@link #eliminarComoAdmin}).
	 */
	void eliminar(Long usuarioAppId, Long partidoId);

	void eliminarComoAdmin(Long partidoId, String usuarioPanel);

	default void eliminarComoAdmin(Long partidoId) {
		eliminarComoAdmin(partidoId, null);
	}

	String MENSAJE_PARTIDO_CON_DATOS =
			"Este partido tiene datos (convocatoria, resultado o retransmisión). Solo se puede borrar desde el panel web.";


	/** Lo que se borraría, para el panel web (ya autenticado por /admin/**). */
	PartidoBorradoResumen resumenBorradoComoAdmin(Long partidoId);

	/**
	 * Cancela un partido (CANCELADO = 1) sin borrarlo, con el mismo
	 * control de permisos que el resto de operaciones "App".
	 */
	void cancelar(Long usuarioAppId, Long partidoId);

	// Lectura pública (sin auth)
	List<PartidoDTO> obtenerUltimosPorEquipo(Long equipoId, int limite);

	List<PartidoDTO> obtenerUltimosPorEquipoNombre(String equipoNombre, int limite);

	List<PartidoDTO> obtenerPorEquipo(Long equipoId);

	/**
	 * Partidos de un equipo que el entrenador puede usar para crear una
	 * convocatoria (los que todavía no tienen convocatoria asociada),
	 * comprobando permisos igual que el resto de operaciones "App".
	 *
	 * @param incluirPartidoId id de un partido a incluir en el listado
	 *                         aunque ya tenga convocatoria (para que,
	 *                         editando una convocatoria existente, su
	 *                         partido vinculado siga siendo
	 *                         seleccionable); puede ser {@code null}.
	 */
	List<PartidoDTO> obtenerPartidosSinConvocatoria(Long usuarioAppId, Long equipoId, Long incluirPartidoId);

	/**
	 * Partidos de un equipo cuya fecha cae dentro del rango indicado,
	 * usado por el endpoint combinado de calendario. Lectura pública
	 * dentro de /api/app (solo exige estar autenticado, sin comprobar
	 * puedeGestionarEquipo), igual que obtenerPorEquipo.
	 */
	List<PartidoDTO> obtenerPorEquipoYRangoFechas(Long equipoId, LocalDate desde, LocalDate hasta);

	/**
	 * Igual que {@link #obtenerPorEquipoYRangoFechas(Long, LocalDate, LocalDate)},
	 * pero además indica si el jugador dado está convocado a cada
	 * partido: {@code true}/{@code false} si el partido ya tiene una
	 * convocatoria creada, o {@code null} si todavía no la tiene (no se
	 * puede afirmar "no convocado" de un partido sin convocatoria).
	 */
	List<PartidoDTO> obtenerPorEquipoYRangoFechas(Long equipoId, LocalDate desde, LocalDate hasta, Long jugadorId);

	// Compatibilidad con el contrato público ya existente
	List<ResultadoDTO> obtenerResultados(String deporte);

	/** La portada del Primer Equipo en castellano. */
	default ResultadoDTO obtenerResultadoPrimerEquipo() {
		return obtenerResultadoPrimerEquipo(null);
	}

	/**
	 * La portada del Primer Equipo: el partido más relevante con su estado en directo y, ya finalizado, sus
	 * goleadores. {@code idioma} ("es", "ca" o "en"; null o desconocido = "es") solo afecta al texto del gol en
	 * propia puerta del rival.
	 */
	ResultadoDTO obtenerResultadoPrimerEquipo(String idioma);

}
