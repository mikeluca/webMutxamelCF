package com.mikedev.mutxamelcf.dao.impl;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.TemaArranque;

@Repository
public class PeriodoFestivoDaoImpl implements PeriodoFestivoDao {

    private static final Logger logger = LoggerFactory.getLogger(PeriodoFestivoDaoImpl.class);

    private static final String COLUMNAS = """
            P.ID, P.TEMPORADA_ID, P.NOMBRE, P.FECHA_INICIO, P.FECHA_FIN, P.TODO_EL_CLUB,
            P.CREADO_POR_USUARIO_APP_ID, P.CREADO_POR_PANEL, P.TEMA_ARRANQUE, P.SOLO_TEMA""";

    /**
     * Los periodos «solo tema» no son festivos: no quitan entrenamientos, no avisan ni salen en el calendario. Toda consulta
     * que use los periodos como festivos pasa por este filtro.
     */
    private static final String QUE_QUITAN_ENTRENAMIENTOS = "P.SOLO_TEMA = 0";

    private final JdbcTemplate jdbcTemplate;

    public PeriodoFestivoDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PeriodoFestivo crear(PeriodoFestivo periodo) {

        String sql = """
                INSERT INTO PERIODOS_FESTIVOS (
                    TEMPORADA_ID, NOMBRE, FECHA_INICIO, FECHA_FIN, TODO_EL_CLUB,
                    CREADO_POR_USUARIO_APP_ID, CREADO_POR_PANEL, TEMA_ARRANQUE, SOLO_TEMA
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[] { "ID" });

            ps.setLong(1, periodo.getTemporadaId());
            ps.setString(2, periodo.getNombre());
            ps.setDate(3, Date.valueOf(periodo.getFechaInicio()));
            ps.setDate(4, Date.valueOf(periodo.getFechaFin()));
            ps.setInt(5, periodo.isTodoElClub() ? 1 : 0);

            if (periodo.getCreadoPorUsuarioAppId() != null) {
                ps.setLong(6, periodo.getCreadoPorUsuarioAppId());
            } else {
                ps.setNull(6, Types.NUMERIC);
            }

            ps.setString(7, periodo.getCreadoPorPanel());
            ps.setString(8, periodo.getTemaArranque() == null ? null : periodo.getTemaArranque().name());
            ps.setInt(9, periodo.isSoloTema() ? 1 : 0);

            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();

        if (key == null) {
            throw new IllegalStateException("No se pudo obtener el ID generado del periodo festivo");
        }

        periodo.setId(key.longValue());
        guardarCategorias(periodo);

        return periodo;
    }

    @Override
    public void actualizar(PeriodoFestivo periodo) {

        jdbcTemplate.update("""
                UPDATE PERIODOS_FESTIVOS
                SET NOMBRE = ?, FECHA_INICIO = ?, FECHA_FIN = ?, TODO_EL_CLUB = ?,
                    TEMA_ARRANQUE = ?, SOLO_TEMA = ?, FECHA_MODIFICACION = SYSTIMESTAMP
                WHERE ID = ?
                """,
                periodo.getNombre(),
                Date.valueOf(periodo.getFechaInicio()),
                Date.valueOf(periodo.getFechaFin()),
                periodo.isTodoElClub() ? 1 : 0,
                periodo.getTemaArranque() == null ? null : periodo.getTemaArranque().name(),
                periodo.isSoloTema() ? 1 : 0,
                periodo.getId());

        jdbcTemplate.update("DELETE FROM PERIODOS_FESTIVOS_CATEGORIA WHERE PERIODO_ID = ?", periodo.getId());
        guardarCategorias(periodo);
    }

    private void guardarCategorias(PeriodoFestivo periodo) {

        if (periodo.isTodoElClub()) {
            return;
        }

        for (String categoria : periodo.getCategorias()) {
            jdbcTemplate.update("INSERT INTO PERIODOS_FESTIVOS_CATEGORIA (PERIODO_ID, CATEGORIA) VALUES (?, ?)",
                    periodo.getId(), categoria);
        }
    }

    @Override
    public void eliminar(Long id) {

        // Por si la base no tuviera el ON DELETE CASCADE: primero las categorías.
        jdbcTemplate.update("DELETE FROM PERIODOS_FESTIVOS_CATEGORIA WHERE PERIODO_ID = ?", id);
        jdbcTemplate.update("DELETE FROM PERIODOS_FESTIVOS WHERE ID = ?", id);
    }

    @Override
    public PeriodoFestivo obtenerPorId(Long id) {

        List<PeriodoFestivo> encontrados = jdbcTemplate.query(
                "SELECT " + COLUMNAS + " FROM PERIODOS_FESTIVOS P WHERE P.ID = ?",
                (rs, n) -> mapRow(rs), id);

        if (encontrados.isEmpty()) {
            return null;
        }

        cargarCategorias(encontrados);

        return encontrados.get(0);
    }

    @Override
    public List<PeriodoFestivo> obtenerPorTemporada(Long temporadaId) {

        List<PeriodoFestivo> periodos = jdbcTemplate.query(
                "SELECT " + COLUMNAS + " FROM PERIODOS_FESTIVOS P WHERE P.TEMPORADA_ID = ?"
                        + " ORDER BY P.FECHA_INICIO, P.FECHA_FIN, P.ID",
                (rs, n) -> mapRow(rs), temporadaId);

        cargarCategorias(periodos);

        return periodos;
    }

    @Override
    public List<PeriodoFestivo> obtenerQueAfectanAEquipo(Long equipoId, java.time.LocalDate desde,
            java.time.LocalDate hasta) {

        return jdbcTemplate.query("""
                SELECT %s
                FROM PERIODOS_FESTIVOS P
                WHERE P.FECHA_INICIO <= ?
                  AND P.FECHA_FIN >= ?
                  AND %s
                  AND (P.TODO_EL_CLUB = 1
                       OR EXISTS (SELECT 1
                                  FROM PERIODOS_FESTIVOS_CATEGORIA C
                                  INNER JOIN EQUIPO E ON E.CATEGORIA = C.CATEGORIA
                                  WHERE C.PERIODO_ID = P.ID AND E.ID = ?))
                ORDER BY P.FECHA_INICIO, P.FECHA_FIN, P.ID
                """.formatted(COLUMNAS, QUE_QUITAN_ENTRENAMIENTOS),
                (rs, n) -> mapRow(rs), Date.valueOf(hasta), Date.valueOf(desde), equipoId);
    }

    @Override
    public PeriodoFestivo obtenerTemaActivo(java.time.LocalDate fecha) {

        List<PeriodoFestivo> encontrados = jdbcTemplate.query("""
                SELECT %s
                FROM PERIODOS_FESTIVOS P
                WHERE P.TODO_EL_CLUB = 1
                  AND P.TEMA_ARRANQUE IS NOT NULL
                  AND P.FECHA_INICIO <= ?
                  AND P.FECHA_FIN >= ?
                ORDER BY P.FECHA_INICIO DESC, P.ID DESC
                """.formatted(COLUMNAS), (rs, n) -> mapRow(rs), Date.valueOf(fecha), Date.valueOf(fecha));

        // Un tema retirado se lee como sin tema (mapRow): se salta y se mira el siguiente periodo
        for (PeriodoFestivo periodo : encontrados) {
            if (periodo.getTemaArranque() != null) {
                return periodo;
            }
        }

        return null;
    }

    @Override
    public List<Long> obtenerEquiposAfectados(boolean todoElClub, List<String> categorias) {

        if (todoElClub) {
            return jdbcTemplate.queryForList("SELECT ID FROM EQUIPO ORDER BY ID", Long.class);
        }

        if (categorias == null || categorias.isEmpty()) {
            return List.of();
        }

        String marcas = String.join(", ", java.util.Collections.nCopies(categorias.size(), "?"));

        return jdbcTemplate.queryForList("SELECT ID FROM EQUIPO WHERE CATEGORIA IN (" + marcas + ") ORDER BY ID",
                Long.class, categorias.toArray());
    }

    private void cargarCategorias(List<PeriodoFestivo> periodos) {

        if (periodos.isEmpty()) {
            return;
        }

        Map<Long, PeriodoFestivo> porId = new HashMap<>();

        for (PeriodoFestivo periodo : periodos) {
            porId.put(periodo.getId(), periodo);
        }

        List<Long> ids = new ArrayList<>(porId.keySet());

        for (int desde = 0; desde < ids.size(); desde += 500) {

            List<Long> trozo = ids.subList(desde, Math.min(desde + 500, ids.size()));
            String marcas = String.join(", ", java.util.Collections.nCopies(trozo.size(), "?"));

            jdbcTemplate.query(
                    "SELECT PERIODO_ID, CATEGORIA FROM PERIODOS_FESTIVOS_CATEGORIA WHERE PERIODO_ID IN (" + marcas
                            + ") ORDER BY CATEGORIA",
                    rs -> {
                        porId.get(rs.getLong("PERIODO_ID")).getCategorias().add(rs.getString("CATEGORIA"));
                    }, trozo.toArray());
        }
    }

    /** Al leer, un valor que ya no existe cuenta como sin tema (y se avisa); no debe romper Festivos ni el calendario. */
    private static TemaArranque leerTema(long periodoId, String valor) {

        try {
            return TemaArranque.desde(valor);
        } catch (IllegalArgumentException e) {
            logger.warn("El periodo festivo {} tiene el tema de arranque '{}', que ya no existe: se trata como sin tema",
                    periodoId, valor);
            return null;
        }
    }

    private static PeriodoFestivo mapRow(ResultSet rs) throws SQLException {

        PeriodoFestivo periodo = new PeriodoFestivo();

        periodo.setId(rs.getLong("ID"));
        periodo.setTemporadaId(rs.getLong("TEMPORADA_ID"));
        periodo.setNombre(rs.getString("NOMBRE"));
        periodo.setFechaInicio(rs.getDate("FECHA_INICIO").toLocalDate());
        periodo.setFechaFin(rs.getDate("FECHA_FIN").toLocalDate());
        periodo.setTodoElClub(rs.getInt("TODO_EL_CLUB") == 1);

        long usuario = rs.getLong("CREADO_POR_USUARIO_APP_ID");

        periodo.setCreadoPorUsuarioAppId(rs.wasNull() ? null : usuario);
        periodo.setCreadoPorPanel(rs.getString("CREADO_POR_PANEL"));
        periodo.setTemaArranque(leerTema(periodo.getId(), rs.getString("TEMA_ARRANQUE")));
        periodo.setSoloTema(rs.getInt("SOLO_TEMA") == 1);

        return periodo;
    }
}
