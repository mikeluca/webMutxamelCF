package com.mikedev.mutxamelcf.dao.impl;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.ActaFfccDao;

@Repository
public class ActaFfccDaoImpl implements ActaFfccDao {

	private final JdbcTemplate jdbcTemplate;

	public ActaFfccDaoImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public Long partidoConCodacta(long codacta) {

		List<Long> ids = jdbcTemplate.queryForList("SELECT ID FROM PARTIDOS WHERE CODACTA_FFCV = ?", Long.class,
				codacta);

		return ids.isEmpty() ? null : ids.get(0);
	}

	@Override
	public Long codactaDelPartido(Long partidoId) {

		List<Long> codigos = jdbcTemplate.queryForList("SELECT CODACTA_FFCV FROM PARTIDOS WHERE ID = ?", Long.class,
				partidoId);

		return codigos.isEmpty() ? null : codigos.get(0);
	}

	@Override
	public void guardarActa(Long partidoId, int golesFavor, int golesContra, String resultado, long codacta,
			LocalDateTime fechaActa) {

		jdbcTemplate.update("""
				UPDATE PARTIDOS
				SET GOLES_FAVOR = ?, GOLES_CONTRA = ?, RESULTADO = ?, CODACTA_FFCV = ?, FECHA_ACTA_FFCV = ?,
				    FECHA_ACTUALIZACION = ?
				WHERE ID = ?
				""", golesFavor, golesContra, resultado, codacta, Timestamp.valueOf(fechaActa),
				Timestamp.valueOf(fechaActa), partidoId);
	}

	@Override
	public Map<Long, Long> jugadoresPorCodigo(Collection<Long> codigos) {

		Map<Long, Long> resultado = new HashMap<>();

		if (codigos == null || codigos.isEmpty()) {
			return resultado;
		}

		String marcadores = codigos.stream().map(c -> "?").collect(Collectors.joining(", "));

		jdbcTemplate.query("SELECT CODIGO_FFCV, ID FROM JUGADORES WHERE CODIGO_FFCV IN (" + marcadores + ")",
				rs -> {
					resultado.put(rs.getLong("CODIGO_FFCV"), rs.getLong("ID"));
				}, codigos.toArray());

		return resultado;
	}

	@Override
	public Long codigoDelJugador(Long jugadorId) {

		List<Long> codigos = jdbcTemplate.queryForList("SELECT CODIGO_FFCV FROM JUGADORES WHERE ID = ?", Long.class,
				jugadorId);

		return codigos.isEmpty() ? null : codigos.get(0);
	}

	@Override
	public void asignarCodigoJugador(Long jugadorId, long codigo) {

		jdbcTemplate.update("UPDATE JUGADORES SET CODIGO_FFCV = ? WHERE ID = ?", codigo, jugadorId);
	}
}
