package com.mikedev.mutxamelcf.dao.impl;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.RivalRetirado;
import com.mikedev.mutxamelcf.model.ResumenBorradoPartido;

@Repository
public class PartidoDaoImpl implements PartidoDao {

	private static final Logger logger = LoggerFactory.getLogger(PartidoDaoImpl.class);

	private static final RowMapper<Partido> PARTIDO_ROW_MAPPER = PartidoDaoImpl::mapRow;

	private static final String CAMPOS_SELECT = """
			P.ID, P.EQUIPO_ID, P.RIVAL, P.DIA, P.HORA, P.CAMPO, P.RESULTADO, P.TIPO,
			P.USUARIO_ACTUALIZO_ID, P.FECHA_ACTUALIZACION, P.CANCELADO,
			P.GOLES_FAVOR, P.GOLES_CONTRA, P.AVISO_RESULTADO_ENVIADO, P.ORIGEN, P.JORNADA, P.ES_LOCAL,
			P.SUSPENDIDO, P.MOTIVO_SUSPENSION,
			P.CLUB_RIVAL_ID, (SELECT CASE WHEN CR.ESCUDO IS NOT NULL THEN CR.ESCUDO_VERSION END
			                  FROM CLUBES_RIVALES CR WHERE CR.ID = P.CLUB_RIVAL_ID) AS ESCUDO_VERSION_RIVAL
			""";

	/*
	 * Sin resultado por ninguna vía: ni goles ni texto (" - " o "-" cuentan
	 * como vacío; en Oracle la cadena vacía es NULL), y sin aviso enviado.
	 */
	private static final String CONDICION_SIN_RESULTADO = """
			(P.GOLES_FAVOR IS NULL
			AND (P.RESULTADO IS NULL OR TRIM(REPLACE(P.RESULTADO, '-', '')) IS NULL))
			""";

	private static final String CONDICION_PENDIENTE_DE_AVISO = CONDICION_SIN_RESULTADO + """
			AND P.AVISO_RESULTADO_ENVIADO = 0
			AND P.SUSPENDIDO = 0
			""";

	/*
	 * DIA es DATE (sin hora) y HORA un VARCHAR2 libre: la hora solo se usa
	 * si es HH:mm válida (con TRIM: el CSV de la FFCV traía "19:30 "); si
	 * no, se usa DIA (medianoche) en vez de dejar que TO_DATE falle
	 * (ORA-01850/01858) y rompa toda la consulta.
	 */
	private static final String INICIO_PARTIDO = """
			(CASE WHEN REGEXP_LIKE(TRIM(P.HORA), '^([01]?[0-9]|2[0-3]):[0-5][0-9]$')
			     THEN TO_DATE(TO_CHAR(P.DIA, 'YYYY-MM-DD') || ' ' || TRIM(P.HORA), 'YYYY-MM-DD HH24:MI')
			     ELSE P.DIA END)
			""";

	private final JdbcTemplate jdbcTemplate;

	private final Clock clock;

	@Autowired
	public PartidoDaoImpl(JdbcTemplate jdbcTemplate, Clock clock) {
		this.jdbcTemplate = jdbcTemplate;
		this.clock = clock;
	}

	/** Con el reloj de Madrid (para los tests y usos sin Spring). */
	public PartidoDaoImpl(JdbcTemplate jdbcTemplate) {
		this(jdbcTemplate, Clock.system(ZoneId.of("Europe/Madrid")));
	}

	@Override
	public Partido crear(Partido partido) {
		logger.debug("Inicio crear: equipoId={}, rival={}", partido.getEquipoId(), partido.getRival());

		String sql = """
				INSERT INTO PARTIDOS (
				    EQUIPO_ID,
				    RIVAL,
				    DIA,
				    HORA,
				    CAMPO,
				    RESULTADO,
				    TIPO,
				    ORIGEN,
				    JORNADA,
				    ES_LOCAL
				)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""";

		KeyHolder keyHolder = new GeneratedKeyHolder();

		jdbcTemplate.update(connection -> {
			PreparedStatement ps = connection.prepareStatement(
					sql,
					new String[] { "ID" });

			ps.setLong(1, partido.getEquipoId());
			ps.setString(2, partido.getRival());

			if (partido.getDia() != null) {
				ps.setDate(3, new java.sql.Date(partido.getDia().getTime()));
			} else {
				ps.setNull(3, Types.DATE);
			}

			ps.setString(4, partido.getHora());
			ps.setString(5, partido.getCampo());
			ps.setString(6, partido.getResultado());
			ps.setString(7, partido.getTipo());
			ps.setString(8, partido.getOrigen() != null ? partido.getOrigen() : Partido.ORIGEN_MANUAL);

			if (partido.getJornada() != null) {
				ps.setInt(9, partido.getJornada());
			} else {
				ps.setNull(9, Types.NUMERIC);
			}

			ps.setInt(10, partido.isLocal() ? 1 : 0);

			return ps;
		}, keyHolder);

		Number key = keyHolder.getKey();

		if (key == null) {
			throw new IllegalStateException(
					"No se pudo obtener el ID generado del partido");
		}

		partido.setId(key.longValue());

		logger.info("Partido creado: id={}, equipoId={}", partido.getId(), partido.getEquipoId());
		logger.debug("Fin crear: id={}", partido.getId());

		return partido;
	}

	@Override
	public void actualizar(Partido partido) {
		logger.debug("Inicio actualizar: id={}", partido.getId());

		String sql = """
				UPDATE PARTIDOS
				SET RIVAL = ?,
				    DIA = ?,
				    HORA = ?,
				    CAMPO = ?,
				    RESULTADO = ?,
				    TIPO = ?,
				    USUARIO_ACTUALIZO_ID = ?,
				    FECHA_ACTUALIZACION = ?,
				    GOLES_FAVOR = ?,
				    GOLES_CONTRA = ?
				WHERE ID = ?
				""";

		java.sql.Date diaSQL = partido.getDia() != null ? new java.sql.Date(partido.getDia().getTime()) : null;

		int filasAfectadas = jdbcTemplate.update(
				sql,
				partido.getRival(),
				diaSQL,
				partido.getHora(),
				partido.getCampo(),
				partido.getResultado(),
				partido.getTipo(),
				partido.getUsuarioActualizoId(),
				partido.getFechaActualizacion(),
				partido.getGolesFavor(),
				partido.getGolesContra(),
				partido.getId());

		logger.info("Partido actualizado: id={}, filasAfectadas={}", partido.getId(), filasAfectadas);
		logger.debug("Fin actualizar: id={}", partido.getId());
	}

	@Override
	public Partido obtenerPorId(Long id) {
		logger.debug("Inicio obtenerPorId: id={}", id);

		String sql = """
				SELECT ID, EQUIPO_ID, RIVAL, DIA, HORA, CAMPO, RESULTADO, TIPO,
				       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, CANCELADO,
				       GOLES_FAVOR, GOLES_CONTRA, AVISO_RESULTADO_ENVIADO, ORIGEN, JORNADA, ES_LOCAL,
				       SUSPENDIDO, MOTIVO_SUSPENSION,
				       CLUB_RIVAL_ID, (SELECT CASE WHEN CR.ESCUDO IS NOT NULL THEN CR.ESCUDO_VERSION END
				                       FROM CLUBES_RIVALES CR WHERE CR.ID = PARTIDOS.CLUB_RIVAL_ID) AS ESCUDO_VERSION_RIVAL
				FROM PARTIDOS
				WHERE ID = ?
				""";

		List<Partido> resultado = jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, id);

		Partido partido = resultado.isEmpty() ? null : resultado.get(0);

		logger.debug("Fin obtenerPorId: id={}, encontrado={}", id, partido != null);

		return partido;
	}

	@Override
	public List<Partido> obtenerPorEquipo(Long equipoId) {
		logger.debug("Inicio obtenerPorEquipo: equipoId={}", equipoId);

		String sql = """
				SELECT ID, EQUIPO_ID, RIVAL, DIA, HORA, CAMPO, RESULTADO, TIPO,
				       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, CANCELADO,
				       GOLES_FAVOR, GOLES_CONTRA, AVISO_RESULTADO_ENVIADO, ORIGEN, JORNADA, ES_LOCAL,
				       SUSPENDIDO, MOTIVO_SUSPENSION,
				       CLUB_RIVAL_ID, (SELECT CASE WHEN CR.ESCUDO IS NOT NULL THEN CR.ESCUDO_VERSION END
				                       FROM CLUBES_RIVALES CR WHERE CR.ID = PARTIDOS.CLUB_RIVAL_ID) AS ESCUDO_VERSION_RIVAL
				FROM PARTIDOS
				WHERE EQUIPO_ID = ?
				ORDER BY DIA DESC, ID DESC
				""";

		List<Partido> partidos = jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, equipoId);

		logger.debug("Fin obtenerPorEquipo: equipoId={}, total={}", equipoId, partidos.size());

		return partidos;
	}

	@Override
	public List<Partido> obtenerUltimosPorEquipo(Long equipoId, int limite) {
		logger.debug("Inicio obtenerUltimosPorEquipo: equipoId={}, limite={}", equipoId, limite);

		String sql = """
				SELECT ID, EQUIPO_ID, RIVAL, DIA, HORA, CAMPO, RESULTADO, TIPO,
				       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, CANCELADO,
				       GOLES_FAVOR, GOLES_CONTRA, AVISO_RESULTADO_ENVIADO, ORIGEN, JORNADA, ES_LOCAL,
				       SUSPENDIDO, MOTIVO_SUSPENSION,
				       CLUB_RIVAL_ID, (SELECT CASE WHEN CR.ESCUDO IS NOT NULL THEN CR.ESCUDO_VERSION END
				                       FROM CLUBES_RIVALES CR WHERE CR.ID = PARTIDOS.CLUB_RIVAL_ID) AS ESCUDO_VERSION_RIVAL
				FROM PARTIDOS
				WHERE EQUIPO_ID = ?
				ORDER BY DIA DESC, ID DESC
				FETCH FIRST ? ROWS ONLY
				""";

		List<Partido> partidos = jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, equipoId, limite);

		logger.debug("Fin obtenerUltimosPorEquipo: equipoId={}, total={}", equipoId, partidos.size());

		return partidos;
	}

	@Override
	public List<Partido> obtenerUltimosConResultado(Long equipoId, LocalDate hasta, int limite) {

		String sql = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				WHERE P.EQUIPO_ID = ?
				  AND P.CANCELADO = 0
				  AND P.SUSPENDIDO = 0
				  AND P.GOLES_FAVOR IS NOT NULL AND P.GOLES_CONTRA IS NOT NULL
				  AND P.DIA <= ?
				ORDER BY P.DIA DESC, P.HORA DESC, P.ID DESC
				FETCH FIRST ? ROWS ONLY
				""";

		return jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, equipoId, java.sql.Date.valueOf(hasta), limite);
	}

	@Override
	public List<Partido> obtenerPartidosSinConvocatoria(Long equipoId, Long incluirPartidoId) {
		logger.debug("Inicio obtenerPartidosSinConvocatoria: equipoId={}, incluirPartidoId={}", equipoId,
				incluirPartidoId);

		/*
		 * LEFT JOIN con CONVOCATORIAS: un partido "sin convocatoria" es
		 * aquel para el que no existe ninguna fila en CONVOCATORIAS con
		 * PARTIDO_ID = P.ID. Se permite colar el partido indicado en
		 * incluirPartidoId aunque ya tenga convocatoria, para que al
		 * editar una convocatoria existente su partido ya vinculado siga
		 * apareciendo en el selector. Se usa -1 como valor "neutro" (no
		 * puede coincidir con ningún ID real) cuando no se quiere incluir
		 * ninguno, para no tener que construir SQL dinámico.
		 */
		/*
		 * Un partido cancelado tampoco se ofrece como "sin convocatoria":
		 * no tiene sentido convocar jugadores para un partido que ya no
		 * se va a disputar. Se excluye salvo que sea el propio
		 * incluirPartidoId (mismo criterio que con los que ya tienen
		 * convocatoria), para no romper la edición de una convocatoria
		 * ya existente si su partido se cancelase después.
		 *
		 * Tampoco se ofrece un partido cuya fecha ya haya pasado: no
		 * tiene sentido convocar para un partido que ya se ha jugado (o
		 * debería haberse jugado). Mismo criterio de excepción con
		 * incluirPartidoId que los dos casos anteriores.
		 */
		String sql = """
				SELECT P.ID, P.EQUIPO_ID, P.RIVAL, P.DIA, P.HORA, P.CAMPO, P.RESULTADO, P.TIPO,
				       P.USUARIO_ACTUALIZO_ID, P.FECHA_ACTUALIZACION, P.CANCELADO,
				       P.GOLES_FAVOR, P.GOLES_CONTRA, P.AVISO_RESULTADO_ENVIADO, P.ORIGEN, P.JORNADA, P.ES_LOCAL,
				       P.SUSPENDIDO, P.MOTIVO_SUSPENSION,
				       P.CLUB_RIVAL_ID, (SELECT CASE WHEN CR.ESCUDO IS NOT NULL THEN CR.ESCUDO_VERSION END
				                         FROM CLUBES_RIVALES CR WHERE CR.ID = P.CLUB_RIVAL_ID) AS ESCUDO_VERSION_RIVAL
				FROM PARTIDOS P
				LEFT JOIN CONVOCATORIAS C ON C.PARTIDO_ID = P.ID
				WHERE P.EQUIPO_ID = ?
				  AND (C.ID IS NULL OR P.ID = ?)
				  AND (P.CANCELADO = 0 OR P.ID = ?)
				  AND (P.SUSPENDIDO = 0 OR P.ID = ?)
				  AND (P.DIA >= TRUNC(SYSDATE) OR P.ID = ?)
				  -- Rival retirado: el partido no se juega, no se ofrece para convocar (misma regla que RivalRetirado.es)
				  AND (P.RIVAL IS NULL OR UPPER(P.RIVAL) NOT LIKE '%RETIRAD%' OR P.ID = ?)
				ORDER BY P.DIA ASC, P.ID ASC
				""";

		long incluirId = incluirPartidoId != null ? incluirPartidoId : -1L;

		List<Partido> partidos = jdbcTemplate.query(
				sql, PARTIDO_ROW_MAPPER, equipoId, incluirId, incluirId, incluirId, incluirId, incluirId);

		logger.debug("Fin obtenerPartidosSinConvocatoria: equipoId={}, total={}", equipoId, partidos.size());

		return partidos;
	}

	@Override
	public Partido obtenerMasRelevantePorEquipoNombre(String equipoNombre, String categoria) {
		logger.debug("Inicio obtenerMasRelevantePorEquipoNombre: equipoNombre={}, categoria={}", equipoNombre,
				categoria);

		/*
		 * La categoria se compara normalizada (UPPER/TRIM), igual que
		 * el nombre del equipo: la categoria es texto libre en el
		 * admin y una diferencia de mayusculas o espacios en blanco
		 * (p.ej. "Primer Equipo " vs "Primer equipo") hacia que esta
		 * consulta no encontrara nunca el partido del primer equipo.
		 */
		String sqlProximo = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				INNER JOIN EQUIPO E ON E.ID = P.EQUIPO_ID
				WHERE UPPER(TRIM(E.NOMBRE)) = UPPER(TRIM(?))
				  AND UPPER(TRIM(E.CATEGORIA)) = UPPER(TRIM(?))
				  AND P.CANCELADO = 0
				  AND P.SUSPENDIDO = 0
				  AND %s
				  AND P.DIA >= TRUNC(SYSDATE)
				ORDER BY P.DIA ASC, P.ID ASC
				FETCH FIRST 1 ROW ONLY
				""".formatted(CONDICION_SIN_RESULTADO);

		String sqlUltimo = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				INNER JOIN EQUIPO E ON E.ID = P.EQUIPO_ID
				WHERE UPPER(TRIM(E.NOMBRE)) = UPPER(TRIM(?))
				  AND UPPER(TRIM(E.CATEGORIA)) = UPPER(TRIM(?))
				  AND P.CANCELADO = 0
				  AND P.SUSPENDIDO = 0
				  AND P.DIA <= TRUNC(SYSDATE)
				ORDER BY P.DIA DESC, P.ID DESC
				FETCH FIRST 1 ROW ONLY
				""";

		/*
		 * Solo la portada del Primer Equipo (la usa obtenerResultadoPrimerEquipo y nada más): además del criterio
		 * compartido, el partido que acaba de terminar se queda hoy y mañana con su resultado y goleadores, aunque
		 * ya haya otro próximo. Un partido de hoy aún sin resultado (por empezar o en juego) manda sobre el de ayer.
		 */
		String sqlRecienJugado = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				INNER JOIN EQUIPO E ON E.ID = P.EQUIPO_ID
				WHERE UPPER(TRIM(E.NOMBRE)) = UPPER(TRIM(?))
				  AND UPPER(TRIM(E.CATEGORIA)) = UPPER(TRIM(?))
				  AND P.CANCELADO = 0
				  AND P.SUSPENDIDO = 0
				  AND NOT %s
				  AND P.DIA <= TRUNC(SYSDATE)
				  AND P.DIA >= TRUNC(SYSDATE - 1)
				ORDER BY P.DIA DESC, P.ID DESC
				FETCH FIRST 1 ROW ONLY
				""".formatted(CONDICION_SIN_RESULTADO);

		Partido resultado = obtenerMasRelevanteConRecienJugado(sqlProximo, sqlRecienJugado, sqlUltimo, equipoNombre,
				categoria);

		logger.debug("Fin obtenerMasRelevantePorEquipoNombre: encontrado={}", resultado != null);

		return resultado;
	}

	@Override
	public Partido obtenerMasRelevantePorEquipo(Long equipoId) {
		logger.debug("Inicio obtenerMasRelevantePorEquipo: equipoId={}", equipoId);

		String sqlProximo = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				WHERE P.EQUIPO_ID = ?
				  AND P.CANCELADO = 0
				  AND %s
				  AND P.DIA >= TRUNC(SYSDATE)
				ORDER BY P.DIA ASC, P.ID ASC
				FETCH FIRST 1 ROW ONLY
				""".formatted(CONDICION_SIN_RESULTADO);

		String sqlUltimo = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				WHERE P.EQUIPO_ID = ?
				  AND P.CANCELADO = 0
				  AND P.DIA <= TRUNC(SYSDATE)
				ORDER BY P.DIA DESC, P.ID DESC
				FETCH FIRST 1 ROW ONLY
				""";

		Partido resultado = obtenerMasRelevante(sqlProximo, sqlUltimo, equipoId);

		logger.debug("Fin obtenerMasRelevantePorEquipo: equipoId={}, encontrado={}", equipoId, resultado != null);

		return resultado;
	}

	/*
	 * Criterio compartido de "partido más relevante": el próximo partido
	 * sin resultado (si lo hay) o, si no hay ninguno futuro, el último
	 * jugado. sqlProximo/sqlUltimo comparten exactamente los mismos
	 * parámetros de filtrado (equipo, por nombre+categoría o por id).
	 */
	private Partido obtenerMasRelevante(String sqlProximo, String sqlUltimo, Object... params) {

		List<Partido> proximos = jdbcTemplate.query(sqlProximo, PARTIDO_ROW_MAPPER, params);

		if (!proximos.isEmpty()) {
			return proximos.get(0);
		}

		List<Partido> ultimos = jdbcTemplate.query(sqlUltimo, PARTIDO_ROW_MAPPER, params);

		return ultimos.isEmpty() ? null : ultimos.get(0);
	}

	/*
	 * Como obtenerMasRelevante, pero si el próximo sin resultado NO es de hoy y el último partido jugado es de hoy o
	 * de ayer y ya tiene resultado, se devuelve ese. Un próximo de hoy (sin resultado) siempre gana.
	 */
	private Partido obtenerMasRelevanteConRecienJugado(String sqlProximo, String sqlRecienJugado, String sqlUltimo,
			Object... params) {

		List<Partido> proximos = jdbcTemplate.query(sqlProximo, PARTIDO_ROW_MAPPER, params);

		if (proximos.isEmpty()) {
			return obtenerMasRelevante(sqlProximo, sqlUltimo, params);
		}

		Partido proximo = proximos.get(0);

		if (esDeHoy(proximo)) {
			return proximo;
		}

		List<Partido> recientes = jdbcTemplate.query(sqlRecienJugado, PARTIDO_ROW_MAPPER, params);

		return recientes.isEmpty() ? proximo : recientes.get(0);
	}

	/** DIA es la fecha sin hora; "hoy" es el de la base de datos, igual que TRUNC(SYSDATE) en las consultas. */
	private boolean esDeHoy(Partido partido) {

		if (partido.getDia() == null) {
			return false;
		}

		LocalDate dia = partido.getDia() instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate()
				: new java.sql.Date(partido.getDia().getTime()).toLocalDate();

		LocalDate hoy = jdbcTemplate.queryForObject("SELECT TRUNC(SYSDATE) FROM DUAL", java.sql.Date.class)
				.toLocalDate();

		return dia.equals(hoy);
	}

	@Override
	public List<Partido> obtenerPorEquipoYRangoFechas(Long equipoId, LocalDate desde, LocalDate hasta) {
		logger.debug("Inicio obtenerPorEquipoYRangoFechas: equipoId={}, desde={}, hasta={}", equipoId, desde, hasta);

		String sql = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				WHERE P.EQUIPO_ID = ?
				  AND P.DIA BETWEEN ? AND ?
				ORDER BY P.DIA ASC, P.ID ASC
				""";

		List<Partido> partidos = jdbcTemplate.query(
				sql,
				PARTIDO_ROW_MAPPER,
				equipoId,
				java.sql.Date.valueOf(desde),
				java.sql.Date.valueOf(hasta));

		logger.debug("Fin obtenerPorEquipoYRangoFechas: equipoId={}, total={}", equipoId, partidos.size());

		return partidos;
	}

	@Override
	public List<Partido> obtenerPorRangoFechas(LocalDate desde, LocalDate hasta) {
		logger.debug("Inicio obtenerPorRangoFechas: desde={}, hasta={}", desde, hasta);

		String sql = "SELECT " + CAMPOS_SELECT + """
				FROM PARTIDOS P
				WHERE P.DIA BETWEEN ? AND ?
				ORDER BY P.DIA ASC, P.ID ASC
				""";

		List<Partido> partidos = jdbcTemplate.query(
				sql,
				PARTIDO_ROW_MAPPER,
				java.sql.Date.valueOf(desde),
				java.sql.Date.valueOf(hasta));

		logger.debug("Fin obtenerPorRangoFechas: total={}", partidos.size());

		return partidos;
	}

	@Override
	public void actualizarClubRival(Long partidoId, Long clubRivalId) {
		jdbcTemplate.update("UPDATE PARTIDOS SET CLUB_RIVAL_ID = ? WHERE ID = ?", clubRivalId, partidoId);
	}

	@Override
	public List<Partido> obtenerSinClubRival(LocalDate hasta) {
		String sql = "SELECT " + CAMPOS_SELECT
				+ " FROM PARTIDOS P WHERE P.CLUB_RIVAL_ID IS NULL AND P.RIVAL IS NOT NULL"
				+ (hasta == null ? "" : " AND (P.DIA IS NULL OR P.DIA <= ?)") + " ORDER BY P.ID";

		return hasta == null ? jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER)
				: jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, java.sql.Date.valueOf(hasta));
	}

	@Override
	public List<Partido> obtenerRivalRetiradoConClub(LocalDate hasta) {
		String sql = "SELECT " + CAMPOS_SELECT
				+ " FROM PARTIDOS P WHERE P.CLUB_RIVAL_ID IS NOT NULL AND UPPER(P.RIVAL) LIKE '%RETIRAD%'"
				+ (hasta == null ? "" : " AND (P.DIA IS NULL OR P.DIA <= ?)") + " ORDER BY P.ID";

		return hasta == null ? jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER)
				: jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, java.sql.Date.valueOf(hasta));
	}

	@Override
	public void actualizarDatosFfcv(Partido partido) {
		logger.debug("Inicio actualizarDatosFfcv: id={}", partido.getId());

		/*
		 * Solo rival, hora, campo, jornada y local, y el día si viene (un aplazamiento detectado por la importación):
		 * el importador nunca toca el resultado, los goles ni el resto de datos del partido.
		 */
		int filasAfectadas = partido.getDia() == null
				? jdbcTemplate.update(
						"UPDATE PARTIDOS SET RIVAL = ?, HORA = ?, CAMPO = ?, JORNADA = ?, ES_LOCAL = ? WHERE ID = ? AND ORIGEN = 'FFCV'",
						partido.getRival(),
						partido.getHora(),
						partido.getCampo(),
						partido.getJornada(),
						partido.isLocal() ? 1 : 0,
						partido.getId())
				: jdbcTemplate.update(
						"UPDATE PARTIDOS SET RIVAL = ?, HORA = ?, CAMPO = ?, JORNADA = ?, ES_LOCAL = ?, DIA = ? WHERE ID = ? AND ORIGEN = 'FFCV'",
						partido.getRival(),
						partido.getHora(),
						partido.getCampo(),
						partido.getJornada(),
						partido.isLocal() ? 1 : 0,
						new java.sql.Date(partido.getDia().getTime()),
						partido.getId());

		logger.info("Partido FFCV actualizado: id={}, filasAfectadas={}", partido.getId(), filasAfectadas);
		logger.debug("Fin actualizarDatosFfcv: id={}", partido.getId());
	}

	@Override
	public void marcarFechaImportacion(java.util.Collection<Long> ids) {

		if (ids == null || ids.isEmpty()) {
			return;
		}

		Timestamp ahora = Timestamp.valueOf(LocalDateTime.now(clock));
		List<Long> lista = new java.util.ArrayList<>(new java.util.LinkedHashSet<>(ids));

		// En trozos: Oracle admite como mucho 1000 elementos en un IN.
		for (int desde = 0; desde < lista.size(); desde += 500) {

			List<Long> trozo = lista.subList(desde, Math.min(desde + 500, lista.size()));

			String marcas = String.join(",", java.util.Collections.nCopies(trozo.size(), "?"));

			Object[] parametros = new Object[trozo.size() + 1];
			parametros[0] = ahora;

			for (int i = 0; i < trozo.size(); i++) {
				parametros[i + 1] = trozo.get(i);
			}

			jdbcTemplate.update(
					"UPDATE PARTIDOS SET FECHA_IMPORTACION = ? WHERE ORIGEN = 'FFCV' AND ID IN (" + marcas + ")",
					parametros);
		}

		logger.info("Fecha de importación marcada: partidos={}", lista.size());
	}

	@Override
	@Transactional
	public void eliminar(Long id) {
		logger.debug("Inicio eliminar: id={}", id);

		/*
		 * Ninguna de estas claves ajenas tiene ON DELETE CASCADE (ORA-02292): se borra en orden, de los hijos al
		 * padre. @Transactional asegura que, si un paso falla (también llamado sin la transacción del servicio),
		 * no queda nada borrado.
		 */
		int eventos = jdbcTemplate.update("DELETE FROM PARTIDO_LIVE_EVENTOS WHERE PARTIDO_ID = ?", id);
		int alineacion = jdbcTemplate.update("DELETE FROM PARTIDO_ALINEACION WHERE PARTIDO_ID = ?", id);
		int estadisticas = jdbcTemplate.update("DELETE FROM PARTIDO_ESTADISTICAS_JUGADOR WHERE PARTIDO_ID = ?", id);
		int justificaciones = jdbcTemplate.update("DELETE FROM JUSTIFICACIONES_FALTA_PARTIDO WHERE PARTIDO_ID = ?",
				id);
		int convocados = jdbcTemplate.update(
				"DELETE FROM CONVOCATORIA_JUGADOR WHERE CONVOCATORIA_ID IN"
						+ " (SELECT ID FROM CONVOCATORIAS WHERE PARTIDO_ID = ?)",
				id);
		int convocatorias = jdbcTemplate.update("DELETE FROM CONVOCATORIAS WHERE PARTIDO_ID = ?", id);

		int filasAfectadas = jdbcTemplate.update(
				"DELETE FROM PARTIDOS WHERE ID = ?",
				id);

		logger.info(
				"Partido eliminado: id={}, filasAfectadas={}, eventos={}, alineacion={}, estadisticas={},"
						+ " justificaciones={}, convocados={}, convocatorias={}",
				id, filasAfectadas, eventos, alineacion, estadisticas, justificaciones, convocados, convocatorias);
		logger.debug("Fin eliminar: id={}", id);
	}

	@Override
	public ResumenBorradoPartido resumenBorrado(Long partidoId) {

		List<Long> convocatorias = jdbcTemplate.queryForList(
				"SELECT ID FROM CONVOCATORIAS WHERE PARTIDO_ID = ?", Long.class, partidoId);

		Long convocatoriaId = convocatorias.isEmpty() ? null : convocatorias.get(0);

		return new ResumenBorradoPartido(
				convocatoriaId,
				convocatoriaId == null ? 0
						: contar("SELECT COUNT(*) FROM CONVOCATORIA_JUGADOR WHERE CONVOCATORIA_ID = ?", convocatoriaId),
				contar("SELECT COUNT(*) FROM PARTIDO_LIVE_EVENTOS WHERE PARTIDO_ID = ?", partidoId),
				contar("SELECT COUNT(*) FROM PARTIDO_ALINEACION WHERE PARTIDO_ID = ?", partidoId),
				contar("SELECT COUNT(*) FROM PARTIDO_ESTADISTICAS_JUGADOR WHERE PARTIDO_ID = ?", partidoId));
	}

	private int contar(String sql, Long id) {
		Integer total = jdbcTemplate.queryForObject(sql, Integer.class, id);
		return total == null ? 0 : total;
	}

	@Override
	public void cancelar(Long id) {
		logger.debug("Inicio cancelar: id={}", id);

		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS SET CANCELADO = 1 WHERE ID = ?",
				id);

		logger.info("Partido cancelado: id={}, filasAfectadas={}", id, filasAfectadas);
		logger.debug("Fin cancelar: id={}", id);
	}

	@Override
	public void suspender(Long id, String motivo, LocalDateTime fecha) {

		/*
		 * Sin resultado ni goles: un directo a medias escribe los goles en PARTIDOS y, suspendido, no hay marcador. Los
		 * eventos del directo no se tocan.
		 */
		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS SET SUSPENDIDO = 1, MOTIVO_SUSPENSION = ?, FECHA_SUSPENSION = ?,"
						+ " GOLES_FAVOR = NULL, GOLES_CONTRA = NULL, RESULTADO = NULL WHERE ID = ?",
				motivo, Timestamp.valueOf(fecha), id);

		logger.info("Partido suspendido: id={}, filasAfectadas={}", id, filasAfectadas);
	}

	@Override
	public void quitarSuspension(Long id) {

		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS SET SUSPENDIDO = 0, MOTIVO_SUSPENSION = NULL, FECHA_SUSPENSION = NULL WHERE ID = ?", id);

		logger.info("Suspension quitada: id={}, filasAfectadas={}", id, filasAfectadas);
	}

	@Override
	public List<Partido> obtenerSuspendidosFfcv(LocalDate desde, LocalDate hasta) {

		String sql = "SELECT " + CAMPOS_SELECT + " FROM PARTIDOS P WHERE P.SUSPENDIDO = 1 AND P.ORIGEN = 'FFCV'"
				+ " AND P.CANCELADO = 0 AND P.DIA BETWEEN ? AND ? ORDER BY P.DIA ASC, P.ID ASC";

		return jdbcTemplate.query(sql, PARTIDO_ROW_MAPPER, java.sql.Date.valueOf(desde), java.sql.Date.valueOf(hasta));
	}

	private static boolean tieneColumna(ResultSet rs, String columna) throws SQLException {
		java.sql.ResultSetMetaData meta = rs.getMetaData();

		if (meta == null) {
			return false;
		}

		for (int i = 1; i <= meta.getColumnCount(); i++) {
			if (columna.equalsIgnoreCase(meta.getColumnLabel(i))) {
				return true;
			}
		}

		return false;
	}

	private static Partido mapRow(ResultSet rs, int rowNum) throws SQLException {

		Partido partido = new Partido();

		partido.setId(rs.getLong("ID"));
		partido.setEquipoId(rs.getLong("EQUIPO_ID"));
		partido.setRival(rs.getString("RIVAL"));
		partido.setDia(rs.getDate("DIA"));
		partido.setHora(rs.getString("HORA"));
		partido.setCampo(rs.getString("CAMPO"));
		partido.setResultado(rs.getString("RESULTADO"));
		partido.setTipo(rs.getString("TIPO"));

		long usuarioActualizoId = rs.getLong("USUARIO_ACTUALIZO_ID");
		partido.setUsuarioActualizoId(rs.wasNull() ? null : usuarioActualizoId);

		partido.setFechaActualizacion(rs.getTimestamp("FECHA_ACTUALIZACION"));
		partido.setCancelado(rs.getInt("CANCELADO") == 1);
		partido.setSuspendido(rs.getInt("SUSPENDIDO") == 1);
		partido.setMotivoSuspension(rs.getString("MOTIVO_SUSPENSION"));

		int golesFavor = rs.getInt("GOLES_FAVOR");
		partido.setGolesFavor(rs.wasNull() ? null : golesFavor);

		int golesContra = rs.getInt("GOLES_CONTRA");
		partido.setGolesContra(rs.wasNull() ? null : golesContra);

		partido.setAvisoResultadoEnviado(rs.getInt("AVISO_RESULTADO_ENVIADO") == 1);

		String origen = rs.getString("ORIGEN");
		partido.setOrigen(origen != null ? origen : Partido.ORIGEN_MANUAL);

		int jornada = rs.getInt("JORNADA");
		partido.setJornada(rs.wasNull() ? null : jornada);

		// Sin la columna informada se asume local (comportamiento anterior).
		int esLocal = rs.getInt("ES_LOCAL");
		partido.setLocal(rs.wasNull() || esLocal == 1);

		// Solo las consultas que unen el club rival traen estas columnas.
		if (tieneColumna(rs, "CLUB_RIVAL_ID")) {
			long clubRivalId = rs.getLong("CLUB_RIVAL_ID");
			partido.setClubRivalId(rs.wasNull() ? null : clubRivalId);
		}

		if (tieneColumna(rs, "ESCUDO_VERSION_RIVAL")) {
			long escudoVersion = rs.getLong("ESCUDO_VERSION_RIVAL");
			partido.setEscudoRivalVersion(rs.wasNull() ? null : escudoVersion);
		}

		return partido;
	}

	@Override
	public List<Partido> obtenerPendientesDeAvisoResultado(LocalDateTime desde, LocalDateTime hasta) {
		logger.debug("Inicio obtenerPendientesDeAvisoResultado: desde={}, hasta={}", desde, hasta);

		String sql = "SELECT " + CAMPOS_SELECT + " FROM PARTIDOS P WHERE P.CANCELADO = 0 AND "
				+ CONDICION_PENDIENTE_DE_AVISO
				// Rival retirado: el partido no se juega, no se recuerda el resultado (misma regla que RivalRetirado.es)
				+ " AND " + RivalRetirado.sqlNoRetirado("P.RIVAL")
				+ " AND " + INICIO_PARTIDO + " >= ? AND " + INICIO_PARTIDO + " <= ?"
				+ " ORDER BY P.DIA ASC, P.ID ASC";

		List<Partido> partidos = jdbcTemplate.query(
				sql,
				PARTIDO_ROW_MAPPER,
				Timestamp.valueOf(desde),
				Timestamp.valueOf(hasta));

		logger.debug("Fin obtenerPendientesDeAvisoResultado: total={}", partidos.size());

		return partidos;
	}

	@Override
	public int marcarAvisosAntiguosComoEnviados(LocalDateTime limite) {
		logger.debug("Inicio marcarAvisosAntiguosComoEnviados: limite={}", limite);

		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS P SET P.AVISO_RESULTADO_ENVIADO = 1 WHERE "
						+ CONDICION_PENDIENTE_DE_AVISO
						+ " AND P.DIA IS NOT NULL AND " + INICIO_PARTIDO + " < ?",
				Timestamp.valueOf(limite));

		logger.info("Avisos de resultado antiguos descartados: filasAfectadas={}", filasAfectadas);

		return filasAfectadas;
	}

	@Override
	public void marcarAvisoResultadoEnviado(Long id) {
		logger.debug("Inicio marcarAvisoResultadoEnviado: id={}", id);

		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS SET AVISO_RESULTADO_ENVIADO = 1 WHERE ID = ?",
				id);

		logger.info("Aviso de resultado marcado como enviado: id={}, filasAfectadas={}", id, filasAfectadas);
		logger.debug("Fin marcarAvisoResultadoEnviado: id={}", id);
	}

	@Override
	public void actualizarAvisoResultadoEnviado(Long id, boolean enviado) {

		int filasAfectadas = jdbcTemplate.update(
				"UPDATE PARTIDOS SET AVISO_RESULTADO_ENVIADO = ? WHERE ID = ?",
				enviado ? 1 : 0, id);

		logger.info("Aviso de resultado actualizado: id={}, enviado={}, filasAfectadas={}", id, enviado,
				filasAfectadas);
	}

	@Override
	public void bloquearPorId(Long id) {

		jdbcTemplate.queryForList("SELECT ID FROM PARTIDOS WHERE ID = ? FOR UPDATE", id);

		logger.debug("Partido bloqueado: id={}", id);
	}

}
