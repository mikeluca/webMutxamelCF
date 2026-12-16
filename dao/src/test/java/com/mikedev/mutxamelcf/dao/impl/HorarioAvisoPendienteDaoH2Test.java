package com.mikedev.mutxamelcf.dao.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.mikedev.mutxamelcf.dao.EsquemaH2;

/** HORARIO_AVISOS_PENDIENTES (sql/2026-12-19_horarios_hora_fin.sql) en H2 modo Oracle. */
class HorarioAvisoPendienteDaoH2Test {

    private JdbcTemplate jdbc;
    private HorarioAvisoPendienteDaoImpl dao;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", ""));
        EsquemaH2.crear(jdbc);
        dao = new HorarioAvisoPendienteDaoImpl(jdbc);
    }

    private static Timestamp a(int hora, int minuto) {
        return Timestamp.valueOf(LocalDateTime.of(2026, 10, 21, hora, minuto));
    }

    @Test
    void marcarVariasVecesDejaUnSoloRegistroConLaUltimaFecha() {
        dao.marcar(10L, a(12, 0));
        dao.marcar(10L, a(12, 3));
        dao.marcar(10L, a(12, 6));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM HORARIO_AVISOS_PENDIENTES", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT FECHA_ULTIMO_CAMBIO FROM HORARIO_AVISOS_PENDIENTES", Timestamp.class))
                .isEqualTo(a(12, 6));
    }

    @Test
    void soloSalenLosEquiposConElUltimoCambioAnteriorAlLimite() {
        dao.marcar(10L, a(12, 0));
        dao.marcar(11L, a(12, 8));

        assertThat(dao.obtenerEquiposConCambioAnteriorA(a(12, 5))).containsExactly(10L);
        assertThat(dao.obtenerEquiposConCambioAnteriorA(a(12, 20))).containsExactly(10L, 11L);
    }

    @Test
    void eliminarQuitaElRegistro() {
        dao.marcar(10L, a(12, 0));
        dao.eliminar(10L);

        assertThat(dao.obtenerEquiposConCambioAnteriorA(a(13, 0))).isEmpty();
    }

    @Test
    void unCambioPosteriorAlLimiteNoSeBorraYElSiguientePasoLoAvisa() {
        dao.marcar(10L, a(12, 0));
        Timestamp limite = a(12, 10);

        // Mientras se enviaba el aviso llegó otro cambio
        dao.marcar(10L, a(12, 11));
        dao.eliminarSiNoHayCambiosPosteriores(10L, limite);

        assertThat(dao.obtenerEquiposConCambioAnteriorA(a(12, 30))).containsExactly(10L);

        // Sin cambios nuevos, sí se borra
        dao.eliminarSiNoHayCambiosPosteriores(10L, a(12, 30));

        assertThat(dao.obtenerEquiposConCambioAnteriorA(a(13, 0))).isEmpty();
    }
}
