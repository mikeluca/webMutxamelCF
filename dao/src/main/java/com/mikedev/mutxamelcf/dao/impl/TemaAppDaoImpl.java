package com.mikedev.mutxamelcf.dao.impl;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.TemaAppDao;
import com.mikedev.mutxamelcf.model.TemaApp;
import com.mikedev.mutxamelcf.model.TemaArranque;

@Repository
public class TemaAppDaoImpl implements TemaAppDao {

    private static final Logger logger = LoggerFactory.getLogger(TemaAppDaoImpl.class);

    private static final String COLUMNAS =
            "T.ID, T.NOMBRE, T.TEMA, T.FECHA_INICIO, T.FECHA_FIN, T.CREADO_POR_USUARIO_APP_ID, T.CREADO_POR_PANEL";

    private final JdbcTemplate jdbcTemplate;

    public TemaAppDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public TemaApp crear(TemaApp tema) {

        String sql = """
                INSERT INTO TEMAS_APP (NOMBRE, TEMA, FECHA_INICIO, FECHA_FIN, CREADO_POR_USUARIO_APP_ID, CREADO_POR_PANEL)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[] { "ID" });

            ps.setString(1, tema.getNombre());
            ps.setString(2, tema.getTema().name());
            ps.setDate(3, Date.valueOf(tema.getFechaInicio()));
            ps.setDate(4, Date.valueOf(tema.getFechaFin()));

            if (tema.getCreadoPorUsuarioAppId() != null) {
                ps.setLong(5, tema.getCreadoPorUsuarioAppId());
            } else {
                ps.setNull(5, Types.NUMERIC);
            }

            ps.setString(6, tema.getCreadoPorPanel());

            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();

        if (key == null) {
            throw new IllegalStateException("No se pudo obtener el ID generado del tema");
        }

        tema.setId(key.longValue());

        return tema;
    }

    @Override
    public void actualizar(TemaApp tema) {

        jdbcTemplate.update("""
                UPDATE TEMAS_APP
                SET NOMBRE = ?, TEMA = ?, FECHA_INICIO = ?, FECHA_FIN = ?, FECHA_MODIFICACION = SYSTIMESTAMP
                WHERE ID = ?
                """, tema.getNombre(), tema.getTema().name(), Date.valueOf(tema.getFechaInicio()),
                Date.valueOf(tema.getFechaFin()), tema.getId());
    }

    @Override
    public void eliminar(Long id) {
        jdbcTemplate.update("DELETE FROM TEMAS_APP WHERE ID = ?", id);
    }

    @Override
    public TemaApp obtenerPorId(Long id) {

        List<TemaApp> encontrados = jdbcTemplate.query("SELECT " + COLUMNAS + " FROM TEMAS_APP T WHERE T.ID = ?",
                (rs, n) -> mapRow(rs), id);

        return encontrados.isEmpty() ? null : encontrados.get(0);
    }

    @Override
    public List<TemaApp> obtenerTodos() {

        return jdbcTemplate.query(
                "SELECT " + COLUMNAS + " FROM TEMAS_APP T ORDER BY T.FECHA_INICIO, T.FECHA_FIN, T.ID",
                (rs, n) -> mapRow(rs));
    }

    @Override
    public List<TemaApp> obtenerActivos(LocalDate fecha) {

        return jdbcTemplate.query("""
                SELECT %s
                FROM TEMAS_APP T
                WHERE T.FECHA_INICIO <= ? AND T.FECHA_FIN >= ?
                ORDER BY T.FECHA_INICIO DESC, T.ID DESC
                """.formatted(COLUMNAS), (rs, n) -> mapRow(rs), Date.valueOf(fecha), Date.valueOf(fecha));
    }

    /** Un valor que ya no existe se lee como null (y se avisa): quien lo use lo salta, no rompe la pantalla. */
    private static TemaArranque leerTema(long id, String valor) {

        try {
            return TemaArranque.desde(valor);
        } catch (IllegalArgumentException e) {
            logger.warn("El tema de la app {} tiene el tema '{}', que ya no existe: se ignora", id, valor);
            return null;
        }
    }

    private static TemaApp mapRow(ResultSet rs) throws SQLException {

        TemaApp tema = new TemaApp();

        tema.setId(rs.getLong("ID"));
        tema.setNombre(rs.getString("NOMBRE"));
        tema.setTema(leerTema(tema.getId(), rs.getString("TEMA")));
        tema.setFechaInicio(rs.getDate("FECHA_INICIO").toLocalDate());
        tema.setFechaFin(rs.getDate("FECHA_FIN").toLocalDate());

        long usuario = rs.getLong("CREADO_POR_USUARIO_APP_ID");

        tema.setCreadoPorUsuarioAppId(rs.wasNull() ? null : usuario);
        tema.setCreadoPorPanel(rs.getString("CREADO_POR_PANEL"));

        return tema;
    }
}
