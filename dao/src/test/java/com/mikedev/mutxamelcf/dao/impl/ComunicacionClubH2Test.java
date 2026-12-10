package com.mikedev.mutxamelcf.dao.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.mikedev.mutxamelcf.dao.RolAppDao;
import com.mikedev.mutxamelcf.model.Comunicacion;

/**
 * Los avisos firmados por el club (sql/2026-12-10_comunicaciones_autor_club.sql): USUARIO_AUTOR_ID NULL. Nada debe fallar ni
 * desaparecer, y van en su propio hilo (contraparte 0).
 */
class ComunicacionClubH2Test {

    private JdbcTemplate jdbc;
    private ComunicacionDaoImpl dao;

    private static final long USUARIO = 5L;
    private static final long ENTRENADOR = 9L;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("CREATE SEQUENCE SEQ_COMUNICACIONES START WITH 1");
        jdbc.execute("""
                CREATE TABLE COMUNICACIONES (ID NUMBER PRIMARY KEY, TITULO VARCHAR2(200), CONTENIDO VARCHAR2(1000),
                    USUARIO_AUTOR_ID NUMBER NULL, FECHA_CREACION TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    FECHA_PUBLICACION TIMESTAMP, ACTIVA NUMBER(1) DEFAULT 1, TIPO VARCHAR2(10) DEFAULT 'GRUPAL')""");
        jdbc.execute("CREATE TABLE COMUNICACION_USUARIO (COMUNICACION_ID NUMBER, USUARIO_APP_ID NUMBER)");
        jdbc.execute("CREATE TABLE USUARIOS_APP (ID NUMBER PRIMARY KEY, FECHA_ELIMINACION TIMESTAMP NULL)");
        jdbc.update("INSERT INTO USUARIOS_APP (ID) VALUES (?)", USUARIO);
        jdbc.update("INSERT INTO USUARIOS_APP (ID) VALUES (?)", ENTRENADOR);

        dao = new ComunicacionDaoImpl(jdbc, mock(RolAppDao.class));
    }

    private long privada(Long autor, String contenido, long... destinatarios) {
        Comunicacion c = new Comunicacion();

        c.setTitulo("T");
        c.setContenido(contenido);
        c.setUsuarioAutorId(autor);
        c.setActiva(1);
        c.setTipo("PRIVADA");
        c.setFechaPublicacion(java.time.LocalDateTime.now());

        long id = dao.guardar(c);

        for (long d : destinatarios) {
            dao.guardarUsuario(id, d);
        }

        return id;
    }

    @Test
    void guardaUnAvisoSinAutorYLoLeeConElAutorNulo() {
        long id = privada(null, "Sin entrenamiento", USUARIO);

        Comunicacion leida = dao.obtenerPorId(id);

        assertThat(leida.getUsuarioAutorId()).isNull();
        assertThat(leida.isDelClub()).isTrue();
        assertThat(leida.autorIdParaApi()).isZero();
        assertThat(jdbc.queryForObject("SELECT USUARIO_AUTOR_ID FROM COMUNICACIONES WHERE ID = ?", Long.class, id)).isNull();
    }

    @Test
    void unaComunicacionNormalSigueConSuAutor() {
        long id = privada(ENTRENADOR, "Hola", USUARIO);

        Comunicacion leida = dao.obtenerPorId(id);

        assertThat(leida.getUsuarioAutorId()).isEqualTo(ENTRENADOR);
        assertThat(leida.isDelClub()).isFalse();
        assertThat(leida.autorIdParaApi()).isEqualTo(ENTRENADOR);
    }

    @Test
    void losChatsPrivadosAgrupanElAvisoDelClubEnSuPropioHiloConContraparteCero() {
        long club = privada(null, "Sin entrenamiento", USUARIO);
        long persona = privada(ENTRENADOR, "Hola", USUARIO);

        List<Comunicacion> privadas = dao.obtenerPrivadasDeUsuario(USUARIO);

        assertThat(privadas).extracting(Comunicacion::getId).containsExactlyInAnyOrder(club, persona);
        assertThat(privadas.stream().filter(c -> c.getId() == club).findFirst().orElseThrow().getContraparteId()).isZero();
        assertThat(privadas.stream().filter(c -> c.getId() == persona).findFirst().orElseThrow().getContraparteId())
                .isEqualTo(ENTRENADOR);
    }

    @Test
    void laConversacionConElClubTraeSusAvisosYLaDeUnaPersonaNoLosMezcla() {
        long club1 = privada(null, "Uno", USUARIO);
        long club2 = privada(null, "Dos", USUARIO);
        long persona = privada(ENTRENADOR, "Hola", USUARIO);
        // Un aviso del club para otra cuenta no es de este hilo
        privada(null, "Para otro", 77L);

        assertThat(dao.obtenerConversacion(USUARIO, 0L)).extracting(Comunicacion::getId).containsExactly(club1, club2);
        assertThat(dao.obtenerConversacionPagina(USUARIO, 0L, null, 20)).extracting(Comunicacion::getId)
                .containsExactly(club2, club1);
        assertThat(dao.obtenerConversacion(USUARIO, ENTRENADOR)).extracting(Comunicacion::getId).containsExactly(persona);
    }

    @Test
    void unaCuentaEliminadaQuitaSuHiloPeroNoElDelClub() {
        privada(null, "Sin entrenamiento", USUARIO);
        privada(ENTRENADOR, "Hola", USUARIO);
        jdbc.update("UPDATE USUARIOS_APP SET FECHA_ELIMINACION = CURRENT_TIMESTAMP WHERE ID = ?", ENTRENADOR);

        assertThat(dao.obtenerPrivadasDeUsuario(USUARIO)).extracting(Comunicacion::getContraparteId).containsExactly(0L);
    }
}
