package com.mikedev.mutxamelcf.dao.impl;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.HorarioBorradorDao;
import com.mikedev.mutxamelcf.model.HorarioBorrador;

@Repository
public class HorarioBorradorDaoImpl implements HorarioBorradorDao {

    private static final String COLUMNAS = """
            ID, TEMPORADA_ID, HORARIO_ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR, OBSERVACIONES, ZONA, ACTIVO, BORRADO, EDITADO,
            BASE_FECHA_ACTUALIZACION, USUARIO_PANEL, FECHA_ACTUALIZACION""";

    private static final RowMapper<HorarioBorrador> ROW_MAPPER = HorarioBorradorDaoImpl::mapRow;

    private final JdbcTemplate jdbcTemplate;

    public HorarioBorradorDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<HorarioBorrador> obtenerPorTemporada(Long temporadaId) {
        return jdbcTemplate.query("SELECT " + COLUMNAS
                + " FROM HORARIOS_BORRADOR WHERE TEMPORADA_ID = ? ORDER BY EQUIPO_ID, DIA_SEMANA, HORA, ID",
                ROW_MAPPER, temporadaId);
    }

    @Override
    public HorarioBorrador obtenerPorId(Long id) {
        List<HorarioBorrador> filas = jdbcTemplate.query("SELECT " + COLUMNAS + " FROM HORARIOS_BORRADOR WHERE ID = ?",
                ROW_MAPPER, id);

        return filas.isEmpty() ? null : filas.get(0);
    }

    @Override
    public HorarioBorrador obtenerPorHorarioId(Long horarioId) {
        List<HorarioBorrador> filas = jdbcTemplate.query(
                "SELECT " + COLUMNAS + " FROM HORARIOS_BORRADOR WHERE HORARIO_ID = ?", ROW_MAPPER, horarioId);

        return filas.isEmpty() ? null : filas.get(0);
    }

    @Override
    public HorarioBorrador crear(HorarioBorrador fila) {

        String sql = """
                INSERT INTO HORARIOS_BORRADOR (TEMPORADA_ID, HORARIO_ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR,
                    OBSERVACIONES, ZONA, ACTIVO, BORRADO, EDITADO, BASE_FECHA_ACTUALIZACION, USUARIO_PANEL, FECHA_ACTUALIZACION)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[] { "ID" });

            ps.setLong(1, fila.getTemporadaId());

            if (fila.getHorarioId() != null) {
                ps.setLong(2, fila.getHorarioId());
            } else {
                ps.setNull(2, Types.NUMERIC);
            }

            ps.setLong(3, fila.getEquipoId());
            ps.setInt(4, fila.getDiaSemana());
            ps.setString(5, fila.getHora());
            ps.setString(6, fila.getHoraFin());
            ps.setString(7, fila.getLugar());
            ps.setString(8, fila.getObservaciones());
            ps.setString(9, fila.getZona());
            ps.setInt(10, fila.isActivo() ? 1 : 0);
            ps.setInt(11, fila.isBorrado() ? 1 : 0);
            ps.setInt(12, fila.isEditado() ? 1 : 0);
            ps.setTimestamp(13, fila.getBaseFechaActualizacion());
            ps.setString(14, fila.getUsuarioPanel());
            ps.setTimestamp(15, fila.getFechaActualizacion());

            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();

        if (key == null) {
            throw new IllegalStateException("No se pudo obtener el ID generado de la fila del borrador");
        }

        fila.setId(key.longValue());

        return fila;
    }

    @Override
    public void actualizar(HorarioBorrador fila) {
        jdbcTemplate.update("""
                UPDATE HORARIOS_BORRADOR
                SET DIA_SEMANA = ?, HORA = ?, HORA_FIN = ?, LUGAR = ?, OBSERVACIONES = ?, ZONA = ?, ACTIVO = ?, BORRADO = ?, EDITADO = ?,
                    BASE_FECHA_ACTUALIZACION = ?, USUARIO_PANEL = ?, FECHA_ACTUALIZACION = ?
                WHERE ID = ?
                """, fila.getDiaSemana(), fila.getHora(), fila.getHoraFin(), fila.getLugar(), fila.getObservaciones(), fila.getZona(),
                fila.isActivo() ? 1 : 0,
                fila.isBorrado() ? 1 : 0, fila.isEditado() ? 1 : 0, fila.getBaseFechaActualizacion(),
                fila.getUsuarioPanel(), fila.getFechaActualizacion(), fila.getId());
    }

    @Override
    public void eliminar(Long id) {
        jdbcTemplate.update("DELETE FROM HORARIOS_BORRADOR WHERE ID = ?", id);
    }

    @Override
    public int eliminarPorTemporada(Long temporadaId) {
        return jdbcTemplate.update("DELETE FROM HORARIOS_BORRADOR WHERE TEMPORADA_ID = ?", temporadaId);
    }

    @Override
    public int eliminarTodos() {
        return jdbcTemplate.update("DELETE FROM HORARIOS_BORRADOR");
    }

    @Override
    public int contarDeOtrasTemporadas(Long temporadaId) {
        Integer total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM HORARIOS_BORRADOR WHERE TEMPORADA_ID <> ?",
                Integer.class, temporadaId);

        return total == null ? 0 : total;
    }

    @Override
    public int copiarPublicados(Long temporadaId, String usuarioPanel, Timestamp ahora) {
        return jdbcTemplate.update("""
                INSERT INTO HORARIOS_BORRADOR (TEMPORADA_ID, HORARIO_ID, EQUIPO_ID, DIA_SEMANA, HORA, HORA_FIN, LUGAR,
                    OBSERVACIONES, ZONA, ACTIVO, BORRADO, EDITADO, BASE_FECHA_ACTUALIZACION, USUARIO_PANEL, FECHA_ACTUALIZACION)
                SELECT H.TEMPORADA_ID, H.ID, H.EQUIPO_ID, H.DIA_SEMANA, H.HORA, H.HORA_FIN, H.LUGAR, H.OBSERVACIONES, H.ZONA, H.ACTIVO, 0, 0,
                       H.FECHA_ACTUALIZACION, ?, ?
                FROM HORARIOS_ENTRENAMIENTO H
                WHERE H.TEMPORADA_ID = ?
                """, usuarioPanel, ahora, temporadaId);
    }

    private static HorarioBorrador mapRow(ResultSet rs, int rowNum) throws SQLException {

        HorarioBorrador fila = new HorarioBorrador();

        fila.setId(rs.getLong("ID"));
        fila.setTemporadaId(rs.getLong("TEMPORADA_ID"));

        long horarioId = rs.getLong("HORARIO_ID");
        fila.setHorarioId(rs.wasNull() ? null : horarioId);

        fila.setEquipoId(rs.getLong("EQUIPO_ID"));
        fila.setDiaSemana(rs.getInt("DIA_SEMANA"));
        fila.setHora(rs.getString("HORA"));
        fila.setHoraFin(rs.getString("HORA_FIN"));
        fila.setLugar(rs.getString("LUGAR"));
        fila.setObservaciones(rs.getString("OBSERVACIONES"));
        fila.setZona(rs.getString("ZONA"));
        fila.setActivo(rs.getInt("ACTIVO") == 1);
        fila.setBorrado(rs.getInt("BORRADO") == 1);
        fila.setEditado(rs.getInt("EDITADO") == 1);
        fila.setBaseFechaActualizacion(rs.getTimestamp("BASE_FECHA_ACTUALIZACION"));
        fila.setUsuarioPanel(rs.getString("USUARIO_PANEL"));
        fila.setFechaActualizacion(rs.getTimestamp("FECHA_ACTUALIZACION"));

        return fila;
    }
}
