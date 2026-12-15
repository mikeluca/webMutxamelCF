package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.mikedev.mutxamelcf.dao.ComunicacionDao;
import com.mikedev.mutxamelcf.dao.EsquemaH2;
import com.mikedev.mutxamelcf.dao.RolAppDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.dao.impl.ComunicacionDaoImpl;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.ComunicacionImagen;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.FcmPushService;
import com.mikedev.mutxamelcf.service.NotificacionAppService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

/**
 * Imágenes en las comunicaciones con un contexto Spring de verdad (proxy @Transactional, gestor de transacciones y
 * el listener AFTER_COMMIT del push) sobre H2 con COMUNICACION_IMAGENES y su ON DELETE CASCADE: el servicio y el DAO
 * son los reales; solo los destinatarios (que salen de tablas de equipos que este test no crea) están preparados.
 */
class ComunicacionImagenesTransaccionalTest {

    private static final Long ADMIN = 1L;
    private static final Long EQUIPO = 5L;
    /** Destinatario en castellano, en valenciano, y alguien sin relación con el equipo. */
    private static final Long JUGADOR_ES = 10L;
    private static final Long JUGADOR_CA = 11L;
    private static final Long AJENO = 99L;

    static final FcmPushService FCM = mock(FcmPushService.class);

    @Configuration
    @EnableTransactionManagement
    static class Config {

        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource(
                    "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        UsuarioAppService usuarioAppService() {
            UsuarioAppService servicio = mock(UsuarioAppService.class);

            when(servicio.tieneRol(ADMIN.intValue(), "ADMIN_APP")).thenReturn(true);
            when(servicio.obtenerIdioma(JUGADOR_ES.intValue())).thenReturn("es");
            when(servicio.obtenerIdioma(JUGADOR_CA.intValue())).thenReturn("ca");

            return servicio;
        }

        @Bean
        NotificacionAppService notificacionAppService() {
            NotificacionAppService servicio = mock(NotificacionAppService.class);

            when(servicio.puedeRecibir(anyLong(), anyString())).thenReturn(true);

            return servicio;
        }

        @Bean
        ComunicacionDao comunicacionDao(JdbcTemplate jdbcTemplate) {
            ComunicacionDao dao = spy(new ComunicacionDaoImpl(jdbcTemplate, mock(RolAppDao.class)));

            // Los equipos y sus miembros viven en tablas que este test no crea
            doReturn(true).when(dao).existeEquipo(EQUIPO);
            doReturn(List.of(JUGADOR_ES, JUGADOR_CA)).when(dao).obtenerUsuariosDelEquipo(EQUIPO);
            doReturn(List.of()).when(dao).obtenerEquiposDeEntrenador(anyLong());
            doReturn(List.of()).when(dao).obtenerEquiposDeFamiliar(anyLong());
            doReturn(List.of()).when(dao).obtenerEquiposDeJugador(anyLong());
            doReturn(List.of(EQUIPO)).when(dao).obtenerEquiposDeJugador(JUGADOR_ES);
            doReturn(List.of(EQUIPO)).when(dao).obtenerEquiposDeJugador(JUGADOR_CA);
            // Las comunicaciones que ven los equipos del usuario: aquí, todas las del test
            doAnswer(inv -> dao.obtenerTodas()).when(dao).obtenerPorEquiposYCategorias(any());

            return dao;
        }

        @Bean
        ComunicacionService comunicacionService(
                ComunicacionDao comunicacionDao, UsuarioAppService usuarioAppService,
                NotificacionAppService notificacionAppService, ApplicationEventPublisher publicador) {

            return new ComunicacionServiceImpl(
                    comunicacionDao, usuarioAppService, notificacionAppService,
                    mock(UsuarioAppVinculoDao.class), publicador);
        }

        @Bean
        ComunicacionPushListener comunicacionPushListener() {
            return new ComunicacionPushListener(FCM);
        }
    }

    private AnnotationConfigApplicationContext contexto;
    private JdbcTemplate jdbc;
    private ComunicacionService servicio;
    private ComunicacionDao dao;

    @BeforeEach
    void setUp() {
        reset(FCM);

        contexto = new AnnotationConfigApplicationContext(Config.class);
        jdbc = contexto.getBean(JdbcTemplate.class);
        servicio = contexto.getBean(ComunicacionService.class);
        dao = contexto.getBean(ComunicacionDao.class);

        jdbc.execute("CREATE SEQUENCE SEQ_COMUNICACIONES");
        jdbc.execute("""
                CREATE TABLE COMUNICACIONES (
                    ID NUMBER PRIMARY KEY, TITULO VARCHAR2(300), CONTENIDO VARCHAR2(1000), USUARIO_AUTOR_ID NUMBER,
                    FECHA_CREACION TIMESTAMP DEFAULT CURRENT_TIMESTAMP, FECHA_PUBLICACION TIMESTAMP,
                    ACTIVA NUMBER(1) DEFAULT 1, TIPO VARCHAR2(20))""");
        jdbc.execute("CREATE TABLE COMUNICACION_EQUIPO (COMUNICACION_ID NUMBER, EQUIPO_ID NUMBER)");
        jdbc.execute("CREATE TABLE COMUNICACION_CATEGORIA (COMUNICACION_ID NUMBER, CATEGORIA VARCHAR2(100))");
        jdbc.execute("CREATE TABLE COMUNICACION_USUARIO (COMUNICACION_ID NUMBER, USUARIO_APP_ID NUMBER)");
        EsquemaH2.crearComunicacionImagenes(jdbc);
    }

    @AfterEach
    void tearDown() {
        contexto.close();
    }

    // ---------------------------------------------------------------------------------------------------------

    private static byte[] imagen(int ancho, int alto, String formato) throws Exception {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, formato, salida);
        return salida.toByteArray();
    }

    private static Comunicacion comunicacion(String contenido) {
        Comunicacion c = new Comunicacion();
        c.setTitulo("Entrenamiento");
        c.setContenido(contenido);
        return c;
    }

    private Comunicacion crear(String contenido, List<byte[]> imagenes) {
        return servicio.crear(comunicacion(contenido), List.of(EQUIPO), null, null, ADMIN, imagenes);
    }

    private int filas(String tabla) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla, Integer.class);
    }

    private void sinPush() {
        verify(FCM, never()).enviarNotificacionAUsuario(anyLong(), anyString(), anyString(), anyString(), anyLong());
        verify(FCM, never()).enviarNotificacionAUsuario(anyLong(), anyString(), anyString(), anyString(), anyLong(),
                any());
    }

    // ---------------------------------------------------------------------------------------------------------

    @Test
    void creaConUnaImagenYSoloConImagenElPushDiceImagen() throws Exception {
        Comunicacion creada = crear("", List.of(imagen(800, 600, "jpg")));

        assertThat(filas("COMUNICACION_IMAGENES")).isEqualTo(1);
        assertThat(creada.getImagenes()).hasSize(1);
        assertThat(creada.getImagenes().get(0).orden()).isEqualTo(1);
        assertThat(creada.getImagenes().get(0).ancho()).isEqualTo(800);
        assertThat(creada.getImagenes().get(0).alto()).isEqualTo(600);

        Map<String, Object> fila = jdbc.queryForMap(
                "SELECT ORDEN, TIPO_MIME, ANCHO, ALTO, TAMANO_BYTES FROM COMUNICACION_IMAGENES");
        assertThat(((Number) fila.get("ORDEN")).intValue()).isEqualTo(1);
        assertThat(fila.get("TIPO_MIME")).isEqualTo("image/jpeg");
        byte[] guardada = jdbc.queryForObject("SELECT IMAGEN FROM COMUNICACION_IMAGENES", byte[].class);
        assertThat(((Number) fila.get("TAMANO_BYTES")).intValue()).isEqualTo(guardada.length);

        // El texto vacío se guarda como un espacio (Oracle trata '' como NULL)
        assertThat(jdbc.queryForObject("SELECT CONTENIDO FROM COMUNICACIONES", String.class)).isBlank();

        // El push sale tras el commit, con el texto de la imagen en el idioma de cada destinatario
        verify(FCM).enviarNotificacionAUsuario(eq(JUGADOR_ES), eq("COMUNICACION"), eq("Entrenamiento"),
                eq("📷 Imagen"), eq(creada.getId()));
        verify(FCM).enviarNotificacionAUsuario(eq(JUGADOR_CA), eq("COMUNICACION"), eq("Entrenamiento"),
                eq("📷 Imatge"), eq(creada.getId()));
    }

    @Test
    void creaConTresImagenesEnSuOrdenYElPushDiceCuantas() throws Exception {
        Comunicacion creada = crear("  ", List.of(imagen(100, 100, "jpg"), imagen(200, 100, "png"), imagen(100, 300, "jpg")));

        assertThat(jdbc.queryForList("SELECT ORDEN FROM COMUNICACION_IMAGENES ORDER BY ORDEN", Integer.class))
                .containsExactly(1, 2, 3);
        assertThat(creada.getImagenes()).extracting(i -> i.orden()).containsExactly(1, 2, 3);
        assertThat(creada.getImagenes()).extracting(i -> i.ancho()).containsExactly(100, 200, 100);

        verify(FCM).enviarNotificacionAUsuario(eq(JUGADOR_ES), eq("COMUNICACION"), eq("Entrenamiento"),
                eq("📷 3 imágenes"), eq(creada.getId()));
        verify(FCM).enviarNotificacionAUsuario(eq(JUGADOR_CA), eq("COMUNICACION"), eq("Entrenamiento"),
                eq("📷 3 imatges"), eq(creada.getId()));
    }

    @Test
    void conTextoElPushLlevaElTextoDeSiempre() throws Exception {
        Comunicacion creada = crear("Mañana entrenamos a las 18:00", List.of(imagen(100, 100, "jpg")));

        verify(FCM).enviarNotificacionAUsuario(JUGADOR_ES, "COMUNICACION", "Entrenamiento",
                "Mañana entrenamos a las 18:00", creada.getId());
        verify(FCM).enviarNotificacionAUsuario(JUGADOR_CA, "COMUNICACION", "Entrenamiento",
                "Mañana entrenamos a las 18:00", creada.getId());
    }

    @Test
    void sinImagenesFuncionaComoSiempre() {
        Comunicacion creada = servicio.crear(comunicacion("Hola equipo"), List.of(EQUIPO), null, null, ADMIN);

        assertThat(filas("COMUNICACIONES")).isEqualTo(1);
        assertThat(filas("COMUNICACION_IMAGENES")).isZero();
        assertThat(creada.getImagenes()).isEmpty();

        verify(FCM).enviarNotificacionAUsuario(JUGADOR_ES, "COMUNICACION", "Entrenamiento", "Hola equipo",
                creada.getId());
    }

    @Test
    void sinImagenesYSinTextoSigueSiendoUnError() {
        assertThatThrownBy(() -> servicio.crear(comunicacion(" "), List.of(EQUIPO), null, null, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> crear("", List.of())).isInstanceOf(IllegalArgumentException.class);

        assertThat(filas("COMUNICACIONES")).isZero();
    }

    @Test
    void laImagenGuardadaNoTieneExifYMideComoMucho1600() throws Exception {
        // Una foto de 4000x2500 con EXIF (orientación y ubicación GPS)
        byte[] jpeg = imagen(4000, 2500, "jpg");
        byte[] exif = ("Exif\0\0MM\0*\0\0\0\u0008\0\0\0\0\0\0GPSLatitude=38.4").getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream conExif = new ByteArrayOutputStream();
        conExif.write(jpeg, 0, 2);
        conExif.write(new byte[] { (byte) 0xFF, (byte) 0xE1, 0, (byte) (exif.length + 2) });
        conExif.write(exif);
        conExif.write(jpeg, 2, jpeg.length - 2);

        crear("Foto", List.of(conExif.toByteArray()));

        byte[] guardada = jdbc.queryForObject("SELECT IMAGEN FROM COMUNICACION_IMAGENES", byte[].class);
        BufferedImage leida = ImageIO.read(new ByteArrayInputStream(guardada));

        assertThat(Math.max(leida.getWidth(), leida.getHeight())).isEqualTo(1600);
        assertThat(new String(guardada, StandardCharsets.ISO_8859_1)).doesNotContain("Exif").doesNotContain("GPS");
        assertThat(jdbc.queryForObject("SELECT ANCHO FROM COMUNICACION_IMAGENES", Integer.class)).isEqualTo(1600);
        assertThat(jdbc.queryForObject("SELECT ALTO FROM COMUNICACION_IMAGENES", Integer.class)).isEqualTo(1000);
    }

    @Test
    void conCuatroImagenesDa400YNoGuardaNiAvisaDeNada() throws Exception {
        byte[] una = imagen(50, 50, "jpg");

        assertThatThrownBy(() -> crear("Fotos", List.of(una, una, una, una)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("3");

        assertThat(filas("COMUNICACIONES")).isZero();
        assertThat(filas("COMUNICACION_IMAGENES")).isZero();
        sinPush();
    }

    @Test
    void unArchivoQueNoEsUnaImagenDa400YNoGuardaNada() throws Exception {
        byte[] texto = "no soy una imagen".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> crear("Fotos", List.of(imagen(50, 50, "jpg"), texto)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(filas("COMUNICACIONES")).isZero();
        assertThat(filas("COMUNICACION_IMAGENES")).isZero();
        sinPush();
    }

    @Test
    void unaImagenDeMasDe8MbSeRechazaAntesDeProcesarla() {
        byte[] enorme = new byte[8 * 1024 * 1024 + 1];

        assertThatThrownBy(() -> crear("Fotos", List.of(enorme))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("8 MB");

        assertThat(filas("COMUNICACIONES")).isZero();
    }

    @Test
    void unMensajePrivadoConImagenDa400() throws Exception {
        assertThatThrownBy(() -> servicio.crear(comunicacion("Hola"), null, null, List.of(JUGADOR_ES), ADMIN,
                List.of(imagen(50, 50, "jpg")))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("privados");

        assertThat(filas("COMUNICACIONES")).isZero();
        assertThat(filas("COMUNICACION_IMAGENES")).isZero();
    }

    @Test
    void siFallaGuardarUnaImagenSeDeshaceTodoYNoSeEnviaElPush() throws Exception {
        doCallRealMethod().doThrow(new IllegalStateException("fallo de la base de datos")).when(dao)
                .guardarImagen(anyLong(), anyInt(), any(byte[].class), anyString(), anyInt(), anyInt());

        byte[] una = imagen(50, 50, "jpg");

        assertThatThrownBy(() -> crear("Fotos", List.of(una, una, una))).isInstanceOf(IllegalStateException.class);

        assertThat(filas("COMUNICACIONES")).isZero();
        assertThat(filas("COMUNICACION_EQUIPO")).isZero();
        assertThat(filas("COMUNICACION_IMAGENES")).isZero();
        sinPush();
    }

    @Test
    void borrarLaComunicacionBorraSusImagenes() throws Exception {
        Comunicacion creada = crear("Fotos", List.of(imagen(50, 50, "jpg"), imagen(60, 60, "jpg")));
        Comunicacion otra = crear("Otra", List.of(imagen(70, 70, "jpg")));

        assertThat(filas("COMUNICACION_IMAGENES")).isEqualTo(3);

        servicio.eliminar(creada.getId(), ADMIN);

        assertThat(filas("COMUNICACION_IMAGENES")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COMUNICACION_ID FROM COMUNICACION_IMAGENES", Long.class))
                .isEqualTo(otra.getId());
    }

    @Test
    void laImagenSoloLaVenQuienPuedeVerLaComunicacion() throws Exception {
        Comunicacion creada = crear("Fotos", List.of(imagen(50, 50, "jpg"), imagen(60, 60, "jpg")));
        Long imagenId = creada.getImagenes().get(1).id();

        // Un destinatario por equipo y el administrador la ven
        ComunicacionImagen vista = servicio.obtenerImagen(creada.getId(), imagenId, JUGADOR_ES);

        assertThat(vista).isNotNull();
        assertThat(vista.orden()).isEqualTo(2);
        assertThat(vista.tipoMime()).isEqualTo("image/jpeg");
        assertThat(ImageIO.read(new ByteArrayInputStream(vista.imagen())).getWidth()).isEqualTo(60);
        assertThat(servicio.obtenerImagen(creada.getId(), imagenId, ADMIN)).isNotNull();

        // Alguien ajeno al equipo, una comunicación que no existe, o una imagen de otra comunicación: nada
        assertThat(servicio.obtenerImagen(creada.getId(), imagenId, AJENO)).isNull();
        assertThat(servicio.obtenerImagen(creada.getId() + 100, imagenId, ADMIN)).isNull();
        assertThat(servicio.obtenerImagen(creada.getId(), imagenId + 100, ADMIN)).isNull();

        Comunicacion otra = crear("Otra", List.of(imagen(50, 50, "jpg")));
        assertThat(servicio.obtenerImagen(otra.getId(), imagenId, ADMIN)).isNull();
    }

    @Test
    void elDetalleDevuelveLasImagenesYUnaComunicacionSinImagenesDevuelveLaListaVacia() throws Exception {
        Comunicacion conImagenes = crear("Fotos", List.of(imagen(50, 40, "jpg"), imagen(60, 80, "jpg")));
        Comunicacion sinImagenes = servicio.crear(comunicacion("Texto"), List.of(EQUIPO), null, null, ADMIN);

        Comunicacion detalle = servicio.obtenerPorId(conImagenes.getId(), JUGADOR_ES);

        assertThat(detalle.getImagenes()).hasSize(2);
        assertThat(detalle.getImagenes().get(0).ancho()).isEqualTo(50);
        assertThat(detalle.getImagenes().get(0).alto()).isEqualTo(40);
        assertThat(detalle.getImagenes().get(1).orden()).isEqualTo(2);

        assertThat(servicio.obtenerPorId(sinImagenes.getId(), JUGADOR_ES).getImagenes()).isEmpty();

        // El dao devuelve las imágenes de varias comunicaciones en una sola consulta
        Map<Long, List<com.mikedev.mutxamelcf.model.ComunicacionImagenInfo>> porComunicacion = dao
                .obtenerImagenes(List.of(conImagenes.getId(), sinImagenes.getId()));

        assertThat(porComunicacion).containsOnlyKeys(conImagenes.getId());
        assertThat(new ArrayList<>(porComunicacion.get(conImagenes.getId()))).hasSize(2);
    }
}
