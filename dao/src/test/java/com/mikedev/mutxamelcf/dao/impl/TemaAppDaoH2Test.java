package com.mikedev.mutxamelcf.dao.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.mikedev.mutxamelcf.dao.EsquemaH2;
import com.mikedev.mutxamelcf.model.TemaApp;
import com.mikedev.mutxamelcf.model.TemaArranque;

/** TEMAS_APP con el esquema de sql/2026-12-27_temas_app.sql (H2 en modo Oracle). */
class TemaAppDaoH2Test {

    private JdbcTemplate jdbc;
    private TemaAppDaoImpl dao;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", ""));
        EsquemaH2.crearTemasApp(jdbc);
        dao = new TemaAppDaoImpl(jdbc);
    }

    private TemaApp tema(String nombre, TemaArranque tema, String inicio, String fin) {
        TemaApp t = new TemaApp();
        t.setNombre(nombre);
        t.setTema(tema);
        t.setFechaInicio(LocalDate.parse(inicio));
        t.setFechaFin(LocalDate.parse(fin));
        t.setCreadoPorPanel("admin");
        return dao.crear(t);
    }

    @Test
    void guardaLeeActualizaYBorra() {
        TemaApp creado = tema("Navidad", TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        TemaApp leido = dao.obtenerPorId(creado.getId());

        assertThat(leido.getNombre()).isEqualTo("Navidad");
        assertThat(leido.getTema()).isEqualTo(TemaArranque.NAVIDAD);
        assertThat(leido.getFechaFin()).isEqualTo(LocalDate.parse("2027-01-06"));
        assertThat(leido.getCreadoPorPanel()).isEqualTo("admin");
        assertThat(leido.getCreadoPorUsuarioAppId()).isNull();

        creado.setTema(TemaArranque.REYES);
        creado.setNombre("Reyes");
        dao.actualizar(creado);

        assertThat(dao.obtenerPorId(creado.getId()).getTema()).isEqualTo(TemaArranque.REYES);

        dao.eliminar(creado.getId());

        assertThat(dao.obtenerPorId(creado.getId())).isNull();
        assertThat(dao.obtenerTodos()).isEmpty();
    }

    @Test
    void obtenerTodosVaPorFecha() {
        tema("B", TemaArranque.VERANO, "2027-06-20", "2027-08-31");
        tema("A", TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        assertThat(dao.obtenerTodos()).extracting(TemaApp::getNombre).containsExactly("A", "B");
    }

    @Test
    void losActivosIncluyenLosExtremosYVanPorInicioMasRecienteYMayorId() {
        tema("Navidad", TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");
        tema("Año Nuevo", TemaArranque.ANO_NUEVO, "2026-12-31", "2027-01-01");
        tema("Uno", TemaArranque.REYES, "2027-02-01", "2027-02-03");
        tema("Dos", TemaArranque.VERANO, "2027-02-01", "2027-02-03");

        assertThat(dao.obtenerActivos(LocalDate.parse("2026-12-22"))).extracting(TemaApp::getNombre)
                .containsExactly("Navidad");
        assertThat(dao.obtenerActivos(LocalDate.parse("2027-01-06"))).extracting(TemaApp::getNombre)
                .containsExactly("Navidad");
        assertThat(dao.obtenerActivos(LocalDate.parse("2026-12-21"))).isEmpty();
        assertThat(dao.obtenerActivos(LocalDate.parse("2027-01-07"))).isEmpty();
        assertThat(dao.obtenerActivos(LocalDate.parse("2026-12-31"))).extracting(TemaApp::getNombre)
                .containsExactly("Año Nuevo", "Navidad");
        assertThat(dao.obtenerActivos(LocalDate.parse("2027-02-02"))).extracting(TemaApp::getNombre)
                .containsExactly("Dos", "Uno");
    }

    @Test
    void unTemaRetiradoEnLaBaseDeDatosSeLeeComoNuloYNoRompeLaLista() {
        // Sin la restriccion CHECK (como si la base la hubiera perdido) un valor que ya no existe no debe romper nada
        jdbc.execute("ALTER TABLE TEMAS_APP DROP CONSTRAINT CK_TEMA_APP_TEMA");
        jdbc.update("INSERT INTO TEMAS_APP (NOMBRE, TEMA, FECHA_INICIO, FECHA_FIN) VALUES ('Pascua', 'PASCUA',"
                + " DATE '2027-03-25', DATE '2027-04-05')");
        tema("Navidad", TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        assertThat(dao.obtenerTodos()).extracting(TemaApp::getTema).containsExactly(TemaArranque.NAVIDAD, null);
        assertThat(dao.obtenerActivos(LocalDate.parse("2027-03-30"))).extracting(TemaApp::getTema).containsExactly((TemaArranque) null);
    }

    @Test
    void elEsquemaRechazaFechasAlReves() {
        assertThatThrownBy(() -> tema("x", TemaArranque.NAVIDAD, "2026-12-22", "2026-12-21"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO TEMAS_APP (NOMBRE, TEMA, FECHA_INICIO, FECHA_FIN)"
                + " VALUES ('x', 'OTRO', DATE '2026-12-01', DATE '2026-12-01')"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
