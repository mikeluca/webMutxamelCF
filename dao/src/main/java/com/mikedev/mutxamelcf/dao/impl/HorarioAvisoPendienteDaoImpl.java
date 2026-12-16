package com.mikedev.mutxamelcf.dao.impl;

import java.sql.Timestamp;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.mikedev.mutxamelcf.dao.HorarioAvisoPendienteDao;

@Repository
public class HorarioAvisoPendienteDaoImpl implements HorarioAvisoPendienteDao {

    private final JdbcTemplate jdbcTemplate;

    public HorarioAvisoPendienteDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void marcar(Long equipoId, Timestamp ahora) {

        jdbcTemplate.update("""
                MERGE INTO HORARIO_AVISOS_PENDIENTES T
                USING (SELECT CAST(? AS NUMBER) AS EQUIPO_ID FROM DUAL) S
                ON (T.EQUIPO_ID = S.EQUIPO_ID)
                WHEN MATCHED THEN UPDATE SET T.FECHA_ULTIMO_CAMBIO = ?
                WHEN NOT MATCHED THEN INSERT (EQUIPO_ID, FECHA_ULTIMO_CAMBIO) VALUES (S.EQUIPO_ID, ?)
                """, equipoId, ahora, ahora);
    }

    @Override
    public List<Long> obtenerEquiposConCambioAnteriorA(Timestamp limite) {

        return jdbcTemplate.queryForList("""
                SELECT EQUIPO_ID FROM HORARIO_AVISOS_PENDIENTES
                WHERE FECHA_ULTIMO_CAMBIO < ?
                ORDER BY FECHA_ULTIMO_CAMBIO, EQUIPO_ID
                """, Long.class, limite);
    }

    @Override
    public void eliminar(Long equipoId) {
        jdbcTemplate.update("DELETE FROM HORARIO_AVISOS_PENDIENTES WHERE EQUIPO_ID = ?", equipoId);
    }

    @Override
    public void eliminarSiNoHayCambiosPosteriores(Long equipoId, Timestamp limite) {
        jdbcTemplate.update("DELETE FROM HORARIO_AVISOS_PENDIENTES WHERE EQUIPO_ID = ? AND FECHA_ULTIMO_CAMBIO <= ?",
                equipoId, limite);
    }
}
