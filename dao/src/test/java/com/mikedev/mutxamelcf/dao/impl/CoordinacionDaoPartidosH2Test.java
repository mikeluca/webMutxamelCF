package com.mikedev.mutxamelcf.dao.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.mikedev.mutxamelcf.dao.EsquemaH2;
import com.mikedev.mutxamelcf.model.PartidoCoordinacion;

/** La consulta de partidos de coordinación con los datos que usa el bloque «Partidos en casa» de Panel → Horarios. */
class CoordinacionDaoPartidosH2Test {

    private JdbcTemplate jdbc;
    private CoordinacionDaoImpl dao;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", ""));

        jdbc.execute("CREATE TABLE TEMPORADAS (ID NUMBER PRIMARY KEY, ACTIVA NUMBER(1))");
        jdbc.execute("CREATE TABLE EQUIPO (ID NUMBER PRIMARY KEY, NOMBRE VARCHAR2(100), CATEGORIA VARCHAR2(50),"
                + " ORDEN VARCHAR2(10), MODALIDAD VARCHAR2(3))");
        jdbc.execute("CREATE TABLE EQUIPO_TEMPORADA (EQUIPO_ID NUMBER, TEMPORADA_ID NUMBER, MODALIDAD VARCHAR2(3))");
        jdbc.execute("CREATE TABLE EQUIPOS_FFCV (ID NUMBER PRIMARY KEY, EQUIPO_ID NUMBER, TEMPORADA_ID NUMBER,"
                + " COMPETICION VARCHAR2(200))");
        jdbc.execute("CREATE TABLE CONVOCATORIAS (ID NUMBER PRIMARY KEY, PARTIDO_ID NUMBER)");
        jdbc.execute("CREATE TABLE PARTIDOS (ID NUMBER PRIMARY KEY, EQUIPO_ID NUMBER, RIVAL VARCHAR2(200), DIA DATE,"
                + " HORA VARCHAR2(10), CAMPO VARCHAR2(200), ES_LOCAL NUMBER(1), CANCELADO NUMBER(1) DEFAULT 0,"
                + " GOLES_FAVOR NUMBER, RESULTADO VARCHAR2(20), ORIGEN VARCHAR2(10), JORNADA NUMBER)");
        EsquemaH2.crearEscudosRivales(jdbc);

        jdbc.update("INSERT INTO TEMPORADAS VALUES (5, 1)");
        jdbc.update("INSERT INTO EQUIPO VALUES (1, 'Alevín A', 'Alevín', '3', 'F11')");
        jdbc.update("INSERT INTO EQUIPO_TEMPORADA VALUES (1, 5, 'F8')");
        jdbc.update("INSERT INTO EQUIPOS_FFCV VALUES (1, 1, 5, 'Alevín Primera')");
        jdbc.update("INSERT INTO EQUIPOS_FFCV VALUES (2, 1, 4, 'Competición de otra temporada')");
        jdbc.update("INSERT INTO PARTIDOS (ID, EQUIPO_ID, RIVAL, DIA, HORA, CAMPO, ES_LOCAL, ORIGEN, JORNADA)"
                + " VALUES (10, 1, 'C.D. Uno', DATE '2026-12-19', '10:00', 'Els Oms', 1, 'FFCV', 12)");
        jdbc.update("INSERT INTO PARTIDOS (ID, EQUIPO_ID, RIVAL, DIA, ES_LOCAL, ORIGEN) VALUES (11, 1, 'Dos', DATE '2026-12-20', NULL, 'MANUAL')");
        jdbc.update("INSERT INTO CONVOCATORIAS VALUES (1, 10)");

        dao = new CoordinacionDaoImpl(jdbc);
    }

    @Test
    void trae_los_datos_del_cuadrante_en_una_sola_consulta() {
        List<PartidoCoordinacion> partidos = dao.partidosEntre(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 21));

        assertThat(partidos).hasSize(2);

        PartidoCoordinacion oficial = partidos.get(0);
        assertThat(oficial.partidoId()).isEqualTo(10L);
        assertThat(oficial.campo()).isEqualTo("Els Oms");
        assertThat(oficial.categoria()).isEqualTo("Alevín");
        // La modalidad es la de la temporada, con la de EQUIPO de respaldo
        assertThat(oficial.modalidad()).isEqualTo("F8");
        assertThat(oficial.ordenEquipo()).isEqualTo("3");
        assertThat(oficial.origen()).isEqualTo("FFCV");
        assertThat(oficial.jornada()).isEqualTo(12);
        assertThat(oficial.competicion()).isEqualTo("Alevín Primera");
        assertThat(oficial.conConvocatoria()).isTrue();
        assertThat(oficial.local()).isTrue();
        assertThat(oficial.clubRivalId()).isNull();
        assertThat(oficial.escudoVersion()).isNull();

        // Sin ES_LOCAL cuenta como local; sin jornada ni campo, nulos
        PartidoCoordinacion manual = partidos.get(1);
        assertThat(manual.local()).isTrue();
        assertThat(manual.jornada()).isNull();
        assertThat(manual.campo()).isNull();
        assertThat(manual.origen()).isEqualTo("MANUAL");
        assertThat(manual.conConvocatoria()).isFalse();
    }

    @Test
    void solo_trae_los_partidos_del_rango() {
        assertThat(dao.partidosEntre(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 25))).isEmpty();
    }

    @Test
    void trae_la_version_del_escudo_solo_si_el_club_tiene_escudo() {
        jdbc.update("INSERT INTO CLUBES_RIVALES (ID, NOMBRE, ESCUDO, ESCUDO_VERSION) VALUES (7, 'Con escudo', X'89504E47', 3)");
        jdbc.update("INSERT INTO CLUBES_RIVALES (ID, NOMBRE, ESCUDO, ESCUDO_VERSION) VALUES (8, 'Sin escudo', NULL, 0)");
        jdbc.update("INSERT INTO PARTIDOS (ID, EQUIPO_ID, RIVAL, DIA, ES_LOCAL, CLUB_RIVAL_ID) VALUES (12, 1, 'Tres', DATE '2026-12-19', 1, 7)");
        jdbc.update("INSERT INTO PARTIDOS (ID, EQUIPO_ID, RIVAL, DIA, ES_LOCAL, CLUB_RIVAL_ID) VALUES (13, 1, 'Cuatro', DATE '2026-12-19', 1, 8)");

        List<PartidoCoordinacion> partidos = dao.partidosEntre(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 19));

        assertThat(partidos).filteredOn(p -> p.partidoId() == 12L).singleElement()
                .satisfies(p -> {
                    assertThat(p.clubRivalId()).isEqualTo(7L);
                    assertThat(p.escudoVersion()).isEqualTo(3L);
                });
        assertThat(partidos).filteredOn(p -> p.partidoId() == 13L).singleElement()
                .satisfies(p -> {
                    assertThat(p.clubRivalId()).isEqualTo(8L);
                    assertThat(p.escudoVersion()).isNull();
                });
    }
}
