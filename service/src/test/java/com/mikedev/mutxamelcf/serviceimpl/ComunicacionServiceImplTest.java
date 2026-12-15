package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.mikedev.mutxamelcf.dao.ComunicacionDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.service.NotificacionAppService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

@ExtendWith(MockitoExtension.class)
class ComunicacionServiceImplTest {

    @Mock
    private ComunicacionDao comunicacionDao;

    @Mock
    private UsuarioAppService usuarioAppService;

    @Mock
    private NotificacionAppService notificacionAppService;

    @Mock
    private UsuarioAppVinculoDao usuarioAppVinculoDao;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ComunicacionServiceImpl service;

    private static final Long USUARIO_ID = 1L;

    @BeforeEach
    void setUp() {
        service = new ComunicacionServiceImpl(
                comunicacionDao, usuarioAppService, notificacionAppService,
                usuarioAppVinculoDao, eventPublisher);
    }

    private Comunicacion comunicacionValida() {
        Comunicacion comunicacion = new Comunicacion();
        comunicacion.setTitulo("Aviso");
        comunicacion.setContenido("Contenido del aviso");
        return comunicacion;
    }

    @Test
    void crearSinNingunDestinatarioLanzaExcepcion() {
        assertThatThrownBy(() -> service.crear(
                        comunicacionValida(), List.of(), List.of(), List.of(), USUARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Debe especificarse");
    }

    @Test
    void crearConEquiposYCategoriasALaVezLanzaExcepcion() {
        assertThatThrownBy(() -> service.crear(
                        comunicacionValida(),
                        List.of(10L),
                        List.of("Infantil"),
                        List.of(),
                        USUARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no a varios tipos a la vez");
    }

    @Test
    void crearConEquiposYDestinatarioALaVezLanzaExcepcion() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));

        assertThatThrownBy(() -> service.crear(
                        comunicacionValida(),
                        List.of(10L),
                        List.of(),
                        List.of(99L),
                        USUARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no a varios tipos a la vez");
    }

    @Test
    void crearConMasDeUnDestinatarioPrivadoLanzaExcepcion() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L, 100L));

        assertThatThrownBy(() -> service.crear(
                        comunicacionValida(),
                        List.of(),
                        List.of(),
                        List.of(99L, 100L),
                        USUARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("solo pueden dirigirse a una persona");
    }

    @Test
    void crearPrivadoSinTituloFuncionaCorrectamenteYSeGuardaConTituloNulo() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(1, "COORDINADOR")).thenReturn(true);
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(700L);

        Comunicacion comunicacion = new Comunicacion();
        comunicacion.setTitulo("Este título se debe ignorar");
        comunicacion.setContenido("Hola, ¿qué tal?");

        Comunicacion resultado = service.crear(
                comunicacion, List.of(), List.of(), List.of(99L), USUARIO_ID);

        assertThat(resultado.getId()).isEqualTo(700L);
        assertThat(resultado.getTitulo()).isNull();
        assertThat(resultado.getTipo()).isEqualTo("PRIVADA");
        org.mockito.Mockito.verify(comunicacionDao).guardarUsuario(700L, 99L);
    }

    @Test
    void crearGrupalSinTituloLanzaExcepcion() {
        Comunicacion comunicacion = new Comunicacion();
        comunicacion.setContenido("Contenido sin título");

        assertThatThrownBy(() -> service.crear(
                        comunicacion, List.of(10L), List.of(), List.of(), USUARIO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("título es obligatorio");
    }

    @Test
    void crearSoloConEquiposFuncionaCorrectamente() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(1, "COORDINADOR")).thenReturn(true);
        when(comunicacionDao.existeEquipo(10L)).thenReturn(true);
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(500L);
        when(comunicacionDao.obtenerUsuariosDelEquipo(10L)).thenReturn(List.of());

        Comunicacion resultado = service.crear(
                comunicacionValida(), List.of(10L), List.of(), List.of(), USUARIO_ID);

        assertThat(resultado.getId()).isEqualTo(500L);
        org.mockito.Mockito.verify(comunicacionDao).guardarEquipo(500L, 10L);
        org.mockito.Mockito.verify(comunicacionDao, org.mockito.Mockito.never())
                .guardarCategoria(anyLong(), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(comunicacionDao, org.mockito.Mockito.never())
                .guardarUsuario(anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void crearGrupalConDestinatarioComprubaLaPreferenciaDeMensajesNoLaDeComunicaciones() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(1, "COORDINADOR")).thenReturn(true);
        when(comunicacionDao.existeEquipo(10L)).thenReturn(true);
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(500L);
        when(comunicacionDao.obtenerUsuariosDelEquipo(10L)).thenReturn(List.of(99L));
        when(notificacionAppService.puedeRecibir(99L, "MENSAJE")).thenReturn(true);

        service.crear(comunicacionValida(), List.of(10L), List.of(), List.of(), USUARIO_ID);

        // El interruptor "Mensajes" de la app (ajustes_page.dart) escribe
        // en la preferencia MENSAJE, no en COMUNICACION (esa la fuerza el
        // cliente siempre a true y no hay forma de desactivarla): si se
        // comprobara COMUNICACION, este envío nunca se bloquearía aunque
        // el usuario tenga los mensajes desactivados.
        org.mockito.Mockito.verify(notificacionAppService).puedeRecibir(99L, "MENSAJE");
        org.mockito.Mockito.verify(notificacionAppService, org.mockito.Mockito.never())
                .puedeRecibir(99L, "COMUNICACION");

        // BE-02: el envio del push ya no es una llamada directa a
        // FcmPushService, sino un evento que se procesa (via
        // ComunicacionPushListener) solo despues de que la transaccion
        // confirme.
        ArgumentCaptor<ComunicacionPushEvent> eventoCaptor = ArgumentCaptor.forClass(ComunicacionPushEvent.class);
        org.mockito.Mockito.verify(eventPublisher).publishEvent(eventoCaptor.capture());
        assertThat(eventoCaptor.getValue().getUsuarioIds()).containsExactly(99L);
    }

    @Test
    void crearGrupalConMensajesDesactivadosNoNotificaAlDestinatario() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(1, "COORDINADOR")).thenReturn(true);
        when(comunicacionDao.existeEquipo(10L)).thenReturn(true);
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(500L);
        when(comunicacionDao.obtenerUsuariosDelEquipo(10L)).thenReturn(List.of(99L));
        when(notificacionAppService.puedeRecibir(99L, "MENSAJE")).thenReturn(false);

        service.crear(comunicacionValida(), List.of(10L), List.of(), List.of(), USUARIO_ID);

        org.mockito.Mockito.verify(notificacionAppService, org.mockito.Mockito.never())
                .crear(anyLong(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(eventPublisher, org.mockito.Mockito.never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void crearGrupalNoNotificaAlPropioAutorAunquePerteneceAlEquipoDestinatario() {
        // El entrenador/coordinador que envía la comunicación puede estar
        // vinculado al mismo equipo (p.ej. como cuerpo técnico) y por tanto
        // aparecer en obtenerUsuariosDelEquipo; no debe generarse ninguna
        // notificación/push para él mismo por algo que ha enviado él.
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(1, "COORDINADOR")).thenReturn(true);
        when(comunicacionDao.existeEquipo(10L)).thenReturn(true);
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(500L);
        when(comunicacionDao.obtenerUsuariosDelEquipo(10L)).thenReturn(List.of(USUARIO_ID, 99L));
        when(notificacionAppService.puedeRecibir(99L, "MENSAJE")).thenReturn(true);

        service.crear(comunicacionValida(), List.of(10L), List.of(), List.of(), USUARIO_ID);

        org.mockito.Mockito.verify(notificacionAppService, org.mockito.Mockito.never())
                .puedeRecibir(org.mockito.ArgumentMatchers.eq(USUARIO_ID), org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(notificacionAppService, org.mockito.Mockito.never())
                .crear(org.mockito.ArgumentMatchers.eq(USUARIO_ID), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());

        ArgumentCaptor<ComunicacionPushEvent> eventoCaptor = ArgumentCaptor.forClass(ComunicacionPushEvent.class);
        org.mockito.Mockito.verify(eventPublisher).publishEvent(eventoCaptor.capture());
        assertThat(eventoCaptor.getValue().getUsuarioIds()).containsExactly(99L);
    }

    @Test
    void listarParaUsuarioNoIncluyeConversacionesPrivadas() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(true);

        Comunicacion grupal = new Comunicacion();
        grupal.setId(5L);
        grupal.setTitulo("Aviso");
        grupal.setContenido("Contenido");
        grupal.setTipo("GRUPAL");

        when(comunicacionDao.obtenerTodas()).thenReturn(List.of(grupal));

        List<com.mikedev.mutxamelcf.model.ComunicacionResponse> resultado =
                service.listarParaUsuario(USUARIO_ID);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).getTipo()).isEqualTo("GRUPAL");
        org.mockito.Mockito.verify(comunicacionDao, org.mockito.Mockito.never())
                .obtenerPrivadasDeUsuario(anyLong());
    }

    @Test
    void listarConversacionesParaUsuarioSoloDevuelvePrivadas() {
        Comunicacion mensaje = new Comunicacion();
        mensaje.setId(8L);
        mensaje.setContenido("Hola");
        mensaje.setUsuarioAutorId(99L);
        mensaje.setContraparteId(99L);
        mensaje.setTipo("PRIVADA");

        when(comunicacionDao.obtenerPrivadasDeUsuario(USUARIO_ID)).thenReturn(List.of(mensaje));
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        List<com.mikedev.mutxamelcf.model.ComunicacionResponse> resultado =
                service.listarConversacionesParaUsuario(USUARIO_ID);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).getTipo()).isEqualTo("PRIVADA");
        assertThat(resultado.get(0).getContraparteId()).isEqualTo(99L);
        org.mockito.Mockito.verify(comunicacionDao, org.mockito.Mockito.never())
                .obtenerTodas();
    }

    private com.mikedev.mutxamelcf.model.ComunicacionResponse conversacionCon(long contraparteId) {
        Comunicacion mensaje = new Comunicacion();
        mensaje.setId(8L);
        mensaje.setContenido("Hola");
        mensaje.setUsuarioAutorId(USUARIO_ID);
        mensaje.setContraparteId(contraparteId);
        mensaje.setTipo("PRIVADA");

        when(comunicacionDao.obtenerPrivadasDeUsuario(USUARIO_ID)).thenReturn(List.of(mensaje));
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        // El autor (el propio usuario) también se resuelve; aquí no importa su nombre.
        org.mockito.Mockito.lenient().when(usuarioAppVinculoDao.obtenerVinculos(USUARIO_ID.intValue()))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.VinculoUsuarioApp("JUGADOR", 1L, "Yo Mismo")));

        return service.listarConversacionesParaUsuario(USUARIO_ID).get(0);
    }

    private com.mikedev.mutxamelcf.model.UsuarioApp cuentaConNombre(String nombre, String apellidos) {
        com.mikedev.mutxamelcf.model.UsuarioApp cuenta = new com.mikedev.mutxamelcf.model.UsuarioApp();
        cuenta.setNombre(nombre);
        cuenta.setApellidos(apellidos);
        return cuenta;
    }

    @Test
    void contraparteSinFichaMuestraElNombreDeLaCuentaYElRolAparte() {
        when(usuarioAppService.obtenerPorId(99)).thenReturn(cuentaConNombre("Juan", "Pérez"));
        when(usuarioAppService.tieneRol(99, "ADMIN_APP")).thenReturn(false);
        when(usuarioAppService.tieneRol(99, "COORDINADOR")).thenReturn(true);

        var respuesta = conversacionCon(99L);

        assertThat(respuesta.getContraparteNombre()).isEqualTo("Juan Pérez");
        assertThat(respuesta.getContraparteRol()).isEqualTo("COORDINADOR");
    }

    @Test
    void contraparteSinFichaNiNombreCaeAlGenericoDelRol() {
        when(usuarioAppService.obtenerPorId(99)).thenReturn(cuentaConNombre(null, null));
        when(usuarioAppService.tieneRol(99, "ADMIN_APP")).thenReturn(true);

        var respuesta = conversacionCon(99L);

        assertThat(respuesta.getContraparteNombre()).isEqualTo("Administrador");
        assertThat(respuesta.getContraparteRol()).isEqualTo("ADMIN_APP");
    }

    @Test
    void contraparteConFichaMantieneElNombreDeLaFichaAunqueLaCuentaTengaOtro() {
        when(usuarioAppVinculoDao.obtenerVinculos(99))
                .thenReturn(List.of(new com.mikedev.mutxamelcf.model.VinculoUsuarioApp("ENTRENADOR", 4L, "Carlos Ruiz")));

        var respuesta = conversacionCon(99L);

        assertThat(respuesta.getContraparteNombre()).isEqualTo("Carlos Ruiz");
        assertThat(respuesta.getContraparteRol()).isEqualTo("ENTRENADOR");
    }

    @Test
    void contraparteEliminadaSeMuestraComoUsuarioEliminado() {
        com.mikedev.mutxamelcf.model.UsuarioApp eliminada = cuentaConNombre(null, null);
        eliminada.setFechaEliminacion(java.sql.Timestamp.valueOf("2026-01-01 00:00:00"));
        when(usuarioAppService.obtenerPorId(99)).thenReturn(eliminada);

        assertThat(conversacionCon(99L).getContraparteNombre()).isEqualTo("Usuario eliminado");
    }

    @Test
    void obtenerConversacionPaginaSinUsuarioLanzaExcepcion() {
        assertThatThrownBy(() -> service.obtenerConversacionPagina(null, 99L, null, null))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void obtenerConversacionPaginaSinOtroUsuarioLanzaExcepcion() {
        assertThatThrownBy(() -> service.obtenerConversacionPagina(USUARIO_ID, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void obtenerConversacionPaginaConUsuarioNoPermitidoLanzaExcepcion() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.obtenerConversacionPagina(USUARIO_ID, 99L, null, null))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void obtenerConversacionPaginaSinLimiteUsaVeinteYReconstruyeElOrdenAscendente() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));

        Comunicacion suyo = new Comunicacion();
        suyo.setId(2L);
        suyo.setContenido("¿Qué tal?");
        suyo.setUsuarioAutorId(99L);

        Comunicacion mio = new Comunicacion();
        mio.setId(1L);
        mio.setContenido("Hola");
        mio.setUsuarioAutorId(USUARIO_ID);

        // El DAO devuelve descendente (mas reciente primero).
        when(comunicacionDao.obtenerConversacionPagina(USUARIO_ID, 99L, null, 20))
                .thenReturn(List.of(suyo, mio));
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        List<com.mikedev.mutxamelcf.model.MensajeConversacionResponse> pagina =
                service.obtenerConversacionPagina(USUARIO_ID, 99L, null, null);

        assertThat(pagina).hasSize(2);
        // Reconstruida a ascendente: el mas antiguo (mio, id=1) primero.
        assertThat(pagina.get(0).getId()).isEqualTo(1L);
        assertThat(pagina.get(0).isEsMia()).isTrue();
        assertThat(pagina.get(1).getId()).isEqualTo(2L);
        assertThat(pagina.get(1).isEsMia()).isFalse();
    }

    @Test
    void obtenerConversacionPaginaConAntesDeIdLoPasaAlDao() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));
        when(comunicacionDao.obtenerConversacionPagina(USUARIO_ID, 99L, 50L, 20))
                .thenReturn(List.of());
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        service.obtenerConversacionPagina(USUARIO_ID, 99L, 50L, null);

        org.mockito.Mockito.verify(comunicacionDao).obtenerConversacionPagina(USUARIO_ID, 99L, 50L, 20);
    }

    @Test
    void obtenerConversacionPaginaAcotaElLimiteMaximo() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));
        when(comunicacionDao.obtenerConversacionPagina(USUARIO_ID, 99L, null, 50))
                .thenReturn(List.of());
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        service.obtenerConversacionPagina(USUARIO_ID, 99L, null, 1000);

        org.mockito.Mockito.verify(comunicacionDao).obtenerConversacionPagina(USUARIO_ID, 99L, null, 50);
    }

    @Test
    void obtenerConversacionPaginaAcotaElLimiteMinimo() {
        when(comunicacionDao.obtenerDestinatariosDirectosPermitidos(USUARIO_ID))
                .thenReturn(List.of(99L));
        when(comunicacionDao.obtenerConversacionPagina(USUARIO_ID, 99L, null, 1))
                .thenReturn(List.of());
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        service.obtenerConversacionPagina(USUARIO_ID, 99L, null, -5);

        org.mockito.Mockito.verify(comunicacionDao).obtenerConversacionPagina(USUARIO_ID, 99L, null, 1);
    }

    @Test
    void marcarConversacionLeidaSoloMarcaLosMensajesDelOtroUsuario() {
        Comunicacion mio = new Comunicacion();
        mio.setId(1L);
        mio.setUsuarioAutorId(USUARIO_ID);

        Comunicacion suyo = new Comunicacion();
        suyo.setId(2L);
        suyo.setUsuarioAutorId(99L);

        when(comunicacionDao.obtenerConversacion(USUARIO_ID, 99L))
                .thenReturn(List.of(mio, suyo));

        service.marcarConversacionLeida(USUARIO_ID, 99L);

        org.mockito.Mockito.verify(notificacionAppService)
                .marcarLeidasPorReferencias(USUARIO_ID, List.of(2L));
    }

    // ---------- avisos firmados por el club (sin autor) ----------

    private Comunicacion avisoDelClub() {
        Comunicacion aviso = new Comunicacion();
        aviso.setId(50L);
        aviso.setTitulo("Sin entrenamiento");
        aviso.setContenido("Alevín A: no hay entrenamiento el 08/12 (Inmaculada).");
        aviso.setUsuarioAutorId(null);
        aviso.setContraparteId(Comunicacion.ID_CLUB);
        aviso.setTipo("PRIVADA");
        return aviso;
    }

    @Test
    void elHiloDelClubSalePropioConNombreMutxamelCfRolClubYAutorCero() {
        when(comunicacionDao.obtenerPrivadasDeUsuario(USUARIO_ID)).thenReturn(List.of(avisoDelClub()));
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        com.mikedev.mutxamelcf.model.ComunicacionResponse hilo = service.listarConversacionesParaUsuario(USUARIO_ID).get(0);

        assertThat(hilo.getAutorNombre()).isEqualTo("Mutxamel CF");
        assertThat(hilo.getAutorRol()).isEqualTo("CLUB");
        assertThat(hilo.getAutorId()).isZero();
        assertThat(hilo.isDelClub()).isTrue();
        assertThat(hilo.getContraparteId()).isZero();
        assertThat(hilo.getContraparteNombre()).isEqualTo("Mutxamel CF");
    }

    @Test
    void unaComunicacionNormalNoLlevaDelClubYConservaSuAutor() {
        com.mikedev.mutxamelcf.model.ComunicacionResponse hilo = conversacionCon(99L);

        assertThat(hilo.isDelClub()).isFalse();
        assertThat(hilo.getAutorId()).isEqualTo(USUARIO_ID);
        assertThat(hilo.getAutorRol()).isNotEqualTo("CLUB");
    }

    @Test
    void losMensajesDelHiloDelClubNoSonMiosYLlevanAutorCero() {
        when(comunicacionDao.obtenerConversacionPagina(USUARIO_ID, 0L, null, 20)).thenReturn(List.of(avisoDelClub()));
        when(notificacionAppService.obtenerNoLeidas(USUARIO_ID)).thenReturn(List.of());

        com.mikedev.mutxamelcf.model.MensajeConversacionResponse mensaje = service
                .obtenerConversacionPagina(USUARIO_ID, 0L, null, null).get(0);

        assertThat(mensaje.getAutorId()).isZero();
        assertThat(mensaje.isDelClub()).isTrue();
        assertThat(mensaje.isEsMia()).isFalse();
    }

    @Test
    void crearPrivadaDelClubGuardaSinAutorYNoSeAceptaSinAutorPorElCaminoNormal() {
        when(comunicacionDao.guardar(org.mockito.ArgumentMatchers.any())).thenReturn(60L);
        when(notificacionAppService.puedeRecibir(7L, "MENSAJE")).thenReturn(true);

        Comunicacion aviso = comunicacionValida();

        service.crearPrivadaDelClub(aviso, List.of(7L), null);

        assertThat(aviso.getUsuarioAutorId()).isNull();
        org.mockito.Mockito.verify(comunicacionDao).guardarUsuario(60L, 7L);

        // Y a "Mutxamel CF" no se le puede escribir: el club (id 0) no es un destinatario permitido
        assertThatThrownBy(() -> service.crear(comunicacionValida(), List.of(), List.of(), List.of(0L), USUARIO_ID))
                .isInstanceOf(SecurityException.class);

        // Una comunicación normal sin usuario sigue sin poder crearse
        assertThatThrownBy(() -> service.crearPrivada(comunicacionValida(), List.of(7L), null))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void listarParaUsuarioLlevaLasImagenesDeCadaAvisoConUnaSolaConsulta() {
        when(usuarioAppService.tieneRol(1, "ADMIN_APP")).thenReturn(true);

        Comunicacion con = new Comunicacion();
        con.setId(5L);
        con.setTitulo("Con fotos");
        con.setContenido("Mirad");
        con.setTipo("GRUPAL");

        Comunicacion sin = new Comunicacion();
        sin.setId(6L);
        sin.setTitulo("Sin fotos");
        sin.setContenido("Texto");
        sin.setTipo("GRUPAL");

        when(comunicacionDao.obtenerTodas()).thenReturn(List.of(con, sin));
        when(comunicacionDao.obtenerImagenes(List.of(5L, 6L))).thenReturn(java.util.Map.of(5L, List.of(
                new com.mikedev.mutxamelcf.model.ComunicacionImagenInfo(50L, 1, 1600, 900),
                new com.mikedev.mutxamelcf.model.ComunicacionImagenInfo(51L, 2, 900, 1600))));

        List<com.mikedev.mutxamelcf.model.ComunicacionResponse> resultado = service.listarParaUsuario(USUARIO_ID);

        assertThat(resultado).hasSize(2);
        assertThat(resultado.stream().filter(r -> r.getId().equals(5L)).findFirst().orElseThrow().getImagenes())
                .extracting(i -> i.id()).containsExactly(50L, 51L);
        assertThat(resultado.stream().filter(r -> r.getId().equals(6L)).findFirst().orElseThrow().getImagenes())
                .isEmpty();
        org.mockito.Mockito.verify(comunicacionDao, org.mockito.Mockito.times(1))
                .obtenerImagenes(org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any());
    }

    @Test
    void crearConMasDeTresImagenesFallaAntesDeTocarLaBaseDeDatos() {
        byte[] una = { 1 };

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.crear(new Comunicacion(), List.of(5L), null,
                null, USUARIO_ID, List.of(una, una, una, una)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("3 imágenes");

        org.mockito.Mockito.verifyNoInteractions(comunicacionDao);
    }
}
