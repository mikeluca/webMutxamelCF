package com.mikedev.mutxamelcf.dao.impl;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.EquipoDeHorario;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;

@Repository
public class HorarioEntrenamientoDaoImpl implements HorarioEntrenamientoDao {

    private static final RowMapper<HorarioEntrenamiento> ROW_MAPPER = HorarioEntrenamientoDaoImpl::mapRow;

    private final JdbcTemplate jdbcTemplate;

    public HorarioEntrenamientoDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public HorarioEntrenamiento crear(HorarioEntrenamiento horario) {

        String sql = """
                INSERT INTO HORARIOS_ENTRENAMIENTO (
                    EQUIPO_ID,
                    DIA_SEMANA,
                    HORA,
                    HORA_FIN,
                    LUGAR,
                    OBSERVACIONES,
                    ZONA,
                    ACTIVO,
                    USUARIO_ACTUALIZO_ID,
                    FECHA_ACTUALIZACION,
                    TEMPORADA_ID
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();
        long temporadaId = TemporadaActivaId.obtener(jdbcTemplate);

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[] { "ID" });

            ps.setLong(1, horario.getEquipoId());
            ps.setInt(2, horario.getDiaSemana());
            ps.setString(3, horario.getHora());
            ps.setString(4, horario.getHoraFin());
            ps.setString(5, horario.getLugar());
            ps.setString(6, horario.getObservaciones());
            ps.setString(7, horario.getZona());
            ps.setInt(8, horario.isActivo() ? 1 : 0);

            if (horario.getUsuarioActualizoId() != null) {
                ps.setLong(9, horario.getUsuarioActualizoId());
            } else {
                ps.setNull(9, Types.NUMERIC);
            }

            ps.setTimestamp(10, horario.getFechaActualizacion());
            ps.setLong(11, temporadaId);

            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();

        if (key == null) {
            throw new IllegalStateException("No se pudo obtener el ID generado del horario de entrenamiento");
        }

        horario.setId(key.longValue());

        return horario;
    }

    @Override
    public void actualizar(HorarioEntrenamiento horario) {

        String sql = """
                UPDATE HORARIOS_ENTRENAMIENTO
                SET DIA_SEMANA = ?,
                    HORA = ?,
                    HORA_FIN = ?,
                    LUGAR = ?,
                    OBSERVACIONES = ?,
                    ZONA = ?,
                    ACTIVO = ?,
                    USUARIO_ACTUALIZO_ID = ?,
                    FECHA_ACTUALIZACION = ?
                WHERE ID = ?
                """;

        jdbcTemplate.update(
                sql,
                horario.getDiaSemana(),
                horario.getHora(),
                horario.getHoraFin(),
                horario.getLugar(),
                horario.getObservaciones(),
                horario.getZona(),
                horario.isActivo() ? 1 : 0,
                horario.getUsuarioActualizoId(),
                horario.getFechaActualizacion(),
                horario.getId());
    }

    @Override
    public HorarioEntrenamiento obtenerPorId(Long id) {

        String sql = """
                SELECT ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR, OBSERVACIONES, ZONA, ACTIVO,
                       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, TEMPORADA_ID
                FROM HORARIOS_ENTRENAMIENTO
                WHERE ID = ?
                """;

        List<HorarioEntrenamiento> resultado = jdbcTemplate.query(sql, ROW_MAPPER, id);

        return resultado.isEmpty() ? null : resultado.get(0);
    }

    @Override
    public List<HorarioEntrenamiento> obtenerActivosPorEquipo(Long equipoId) {

        String sql = """
                SELECT ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR, OBSERVACIONES, ZONA, ACTIVO,
                       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, TEMPORADA_ID
                FROM HORARIOS_ENTRENAMIENTO
                WHERE EQUIPO_ID = ?
                  AND ACTIVO = 1
                  AND (? < 0 OR TEMPORADA_ID = ?)
                ORDER BY DIA_SEMANA ASC, HORA ASC
                """;

        // Solo los de la temporada activa (sin temporada activa no se filtra)
        long temporadaId = TemporadaActivaId.obtenerOMenosUno(jdbcTemplate);

        return jdbcTemplate.query(sql, ROW_MAPPER, equipoId, temporadaId, temporadaId);
    }

    @Override
    public List<HorarioEntrenamiento> obtenerTodosActivos() {

        String sql = """
                SELECT ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR, OBSERVACIONES, ZONA, ACTIVO,
                       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, TEMPORADA_ID
                FROM HORARIOS_ENTRENAMIENTO
                WHERE ACTIVO = 1
                  AND (? < 0 OR TEMPORADA_ID = ?)
                ORDER BY EQUIPO_ID ASC, DIA_SEMANA ASC
                """;

        // Solo los de la temporada activa (sin temporada activa no se filtra)
        long temporadaId = TemporadaActivaId.obtenerOMenosUno(jdbcTemplate);

        return jdbcTemplate.query(sql, ROW_MAPPER, temporadaId, temporadaId);
    }

    @Override
    public List<HorarioEntrenamiento> obtenerPorTemporada(Long temporadaId) {

        String sql = """
                SELECT ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR, OBSERVACIONES, ZONA, ACTIVO,
                       USUARIO_ACTUALIZO_ID, FECHA_ACTUALIZACION, TEMPORADA_ID
                FROM HORARIOS_ENTRENAMIENTO
                WHERE TEMPORADA_ID = ?
                ORDER BY EQUIPO_ID ASC, DIA_SEMANA ASC, HORA ASC
                """;

        return jdbcTemplate.query(sql, ROW_MAPPER, temporadaId);
    }

    @Override
    public List<EquipoDeHorario> obtenerEquiposDeTemporada(Long temporadaId) {

        String sql = """
                SELECT E.ID, E.NOMBRE, E.CATEGORIA, E.DEPORTE, E.ORDEN, ET.ACTIVO
                FROM EQUIPO E
                LEFT JOIN EQUIPO_TEMPORADA ET ON ET.EQUIPO_ID = E.ID AND ET.TEMPORADA_ID = ?
                WHERE ET.ACTIVO = 1
                   OR EXISTS (SELECT 1 FROM HORARIOS_ENTRENAMIENTO H
                              WHERE H.EQUIPO_ID = E.ID AND H.TEMPORADA_ID = ?)
                ORDER BY E.DEPORTE, E.ORDEN, E.NOMBRE
                """;

        return jdbcTemplate.query(sql, (rs, n) -> new EquipoDeHorario(rs.getLong("ID"), rs.getString("NOMBRE"),
                rs.getString("CATEGORIA"), rs.getString("DEPORTE"), rs.getString("ORDEN"), rs.getInt("ACTIVO") == 1),
                temporadaId, temporadaId);
    }

    @Override
    public List<String> obtenerLugaresDeTemporada(Long temporadaId) {

        return jdbcTemplate.queryForList("""
                SELECT DISTINCT LUGAR FROM HORARIOS_ENTRENAMIENTO
                WHERE TEMPORADA_ID = ? AND LUGAR IS NOT NULL
                ORDER BY LUGAR
                """, String.class, temporadaId);
    }

    @Override
    public Long obtenerUltimoUsuarioQueActualizo(Long equipoId) {

        List<Long> usuarios = jdbcTemplate.query("""
                SELECT USUARIO_ACTUALIZO_ID FROM HORARIOS_ENTRENAMIENTO
                WHERE EQUIPO_ID = ?
                ORDER BY FECHA_ACTUALIZACION DESC, ID DESC
                """, (rs, n) -> {
                    long id = rs.getLong(1);
                    return rs.wasNull() ? null : id;
                }, equipoId);

        return usuarios.isEmpty() ? null : usuarios.get(0);
    }

    private static HorarioEntrenamiento mapRow(ResultSet rs, int rowNum) throws SQLException {

        HorarioEntrenamiento horario = new HorarioEntrenamiento();

        horario.setId(rs.getLong("ID"));
        horario.setEquipoId(rs.getLong("EQUIPO_ID"));
        horario.setDiaSemana(rs.getInt("DIA_SEMANA"));
        horario.setHora(rs.getString("HORA"));
        horario.setHoraFin(rs.getString("HORA_FIN"));
        horario.setLugar(rs.getString("LUGAR"));
        horario.setObservaciones(rs.getString("OBSERVACIONES"));
        horario.setZona(rs.getString("ZONA"));
        horario.setActivo(rs.getInt("ACTIVO") == 1);

        long usuarioActualizoId = rs.getLong("USUARIO_ACTUALIZO_ID");
        horario.setUsuarioActualizoId(rs.wasNull() ? null : usuarioActualizoId);

        long temporada = rs.getLong("TEMPORADA_ID");
        horario.setTemporadaId(rs.wasNull() ? null : temporada);
        horario.setFechaActualizacion(rs.getTimestamp("FECHA_ACTUALIZACION"));

        return horario;
    }

}
