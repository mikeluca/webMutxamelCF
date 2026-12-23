package com.mikedev.mutxamelcf.dao.impl;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.EstadisticasPublicasDao;
import com.mikedev.mutxamelcf.model.AlineacionPartido;
import com.mikedev.mutxamelcf.model.EstadisticaPartidoJugador;
import com.mikedev.mutxamelcf.model.JugadorEstadistico;
import com.mikedev.mutxamelcf.model.PartidoEstadistico;
import com.mikedev.mutxamelcf.model.RivalRetirado;

@Repository
public class EstadisticasPublicasDaoImpl implements EstadisticasPublicasDao {

	private final JdbcTemplate jdbcTemplate;

	public EstadisticasPublicasDaoImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public List<PartidoEstadistico> partidos(Long equipoId, LocalDate desde, LocalDate hasta) {

		String sql = """
				SELECT ID, RIVAL, DIA, HORA, JORNADA, ES_LOCAL, TIPO, GOLES_FAVOR, GOLES_CONTRA
				FROM PARTIDOS
				WHERE EQUIPO_ID = ?
				  AND CANCELADO = 0
				  AND SUSPENDIDO = 0
				  AND DIA BETWEEN ? AND ?
				  AND TIPO IN ('LIGA', 'COPA')
				  AND GOLES_FAVOR IS NOT NULL
				  AND GOLES_CONTRA IS NOT NULL
				  AND """ + " " + RivalRetirado.sqlNoRetirado("RIVAL") + " ORDER BY DIA, HORA, ID";

		return jdbcTemplate.query(sql, (rs, n) -> {

			int jornada = rs.getInt("JORNADA");
			Integer jornadaOpcional = rs.wasNull() ? null : jornada;

			return new PartidoEstadistico(rs.getLong("ID"), rs.getString("RIVAL"),
					rs.getDate("DIA").toLocalDate(), rs.getString("HORA"), jornadaOpcional,
					rs.getInt("ES_LOCAL") == 1, rs.getString("TIPO"), rs.getInt("GOLES_FAVOR"),
					rs.getInt("GOLES_CONTRA"));
		}, equipoId, Date.valueOf(desde), Date.valueOf(hasta));
	}

	@Override
	public List<AlineacionPartido> alineaciones(Collection<Long> partidoIds) {

		if (partidoIds == null || partidoIds.isEmpty()) {
			return List.of();
		}

		return jdbcTemplate.query(
				"SELECT PARTIDO_ID, JUGADOR_ID, TITULAR FROM PARTIDO_ALINEACION WHERE PARTIDO_ID IN ("
						+ marcadores(partidoIds) + ") ORDER BY PARTIDO_ID, TITULAR DESC, ORDEN, ID",
				(rs, n) -> new AlineacionPartido(rs.getLong("PARTIDO_ID"), rs.getLong("JUGADOR_ID"),
						rs.getInt("TITULAR") == 1),
				partidoIds.toArray());
	}

	@Override
	public List<EstadisticaPartidoJugador> estadisticas(Collection<Long> partidoIds) {

		if (partidoIds == null || partidoIds.isEmpty()) {
			return List.of();
		}

		return jdbcTemplate.query("""
				SELECT PARTIDO_ID, JUGADOR_ID, COALESCE(GOLES, 0) AS GOLES,
				       COALESCE(TARJETAS_AMARILLAS, 0) AS AMARILLAS, COALESCE(TARJETA_ROJA, 0) AS ROJAS
				FROM PARTIDO_ESTADISTICAS_JUGADOR
				WHERE PARTIDO_ID IN (""" + marcadores(partidoIds) + ")",
				(rs, n) -> new EstadisticaPartidoJugador(rs.getLong("PARTIDO_ID"), rs.getLong("JUGADOR_ID"),
						rs.getInt("GOLES"), rs.getInt("AMARILLAS"), rs.getInt("ROJAS")),
				partidoIds.toArray());
	}

	@Override
	public List<JugadorEstadistico> jugadores(Collection<Long> jugadorIds, Long temporadaId) {

		if (jugadorIds == null || jugadorIds.isEmpty()) {
			return List.of();
		}

		List<Object> parametros = new ArrayList<>();
		parametros.add(temporadaId);
		parametros.addAll(jugadorIds);

		return jdbcTemplate.query("""
				SELECT J.ID, COALESCE(JT.DORSAL, J.DORSAL) AS DORSAL, J.POSICION, J.ANIO_NACIMIENTO, J.EQUIPO_ID
				FROM JUGADORES J
				LEFT JOIN JUGADOR_TEMPORADA JT ON JT.JUGADOR_ID = J.ID AND JT.TEMPORADA_ID = ?
				WHERE J.ID IN (""" + marcadores(jugadorIds) + ")", (rs, n) -> {

			int dorsal = rs.getInt("DORSAL");
			Integer numero = rs.wasNull() ? null : dorsal;

			int anio = rs.getInt("ANIO_NACIMIENTO");
			Integer anioNacimiento = rs.wasNull() ? null : anio;

			long equipo = rs.getLong("EQUIPO_ID");
			Long equipoId = rs.wasNull() ? null : equipo;

			return new JugadorEstadistico(rs.getLong("ID"), numero, rs.getString("POSICION"), anioNacimiento,
					equipoId);
		}, parametros.toArray());
	}

	private static String marcadores(Collection<?> ids) {
		return ids.stream().map(id -> "?").collect(Collectors.joining(", "));
	}
}
