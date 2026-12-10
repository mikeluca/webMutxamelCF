package com.mikedev.mutxamelcf.serviceimpl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaPartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoAlineacionDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoEstadisticaJugadorDao;
import com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao;
import com.mikedev.mutxamelcf.model.AlineacionJugador;
import com.mikedev.mutxamelcf.model.Convocatoria;
import com.mikedev.mutxamelcf.model.ConvocatoriaJugador;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse.AlineacionEnVivo;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse.Convocado;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse.EventoEnVivo;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse.PartidoDisponible;
import com.mikedev.mutxamelcf.model.EstadoPartidoEnVivoResponse.UltimoEventoDeshacible;
import com.mikedev.mutxamelcf.model.JugadorBasico;
import com.mikedev.mutxamelcf.model.JustificacionFaltaPartido;
import com.mikedev.mutxamelcf.model.IdiomaApp;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.RivalRetirado;
import com.mikedev.mutxamelcf.model.TextoDifusion;
import com.mikedev.mutxamelcf.model.PartidoEstadisticaJugador;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;
import com.mikedev.mutxamelcf.model.RelojPartido;
import com.mikedev.mutxamelcf.service.FcmPushService;
import com.mikedev.mutxamelcf.service.NotificacionAppService;
import com.mikedev.mutxamelcf.service.PartidoEnVivoService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

@Service
public class PartidoEnVivoServiceImpl implements PartidoEnVivoService {

    private static final Logger logger = LoggerFactory.getLogger(PartidoEnVivoServiceImpl.class);

    /*
     * Los avisos del partido en directo caen dentro de la categoría de
     * preferencias "Resultados" (ver PreferenciasNotificacionService):
     * quien la tenga desactivada no debe recibirlos.
     */
    private static final String TIPO_PUSH = "RESULTADO";

    /*
     * Topic de FCM para quien sigue la retransmisión sin tener cuenta
     * en la app (suscripción anónima gestionada por la propia app). La
     * app se encarga de desuscribir a los usuarios con cuenta al
     * iniciar sesión, para que no reciban el aviso duplicado.
     */
    private static final String TOPIC_RESULTADOS = "resultados";

    /*
     * En EQUIPO, la fila del primer equipo tiene NOMBRE = "Primer Equipo"
     * (no "Mutxamel C.F.", que es el nombre del club, no de esa fila).
     */
    private static final String EQUIPO_PRIMER_EQUIPO = "Primer Equipo";

    /*
     * BE-02: si enviarGolFavor() tarda en responder (el push a todos los
     * usuarios podía superar el timeout de la app), el retransmisor podía
     * reintentar la misma acción y sumar el mismo gol dos veces. Se descarta
     * como reintento cualquier gol del mismo autor que llegue dentro de esta
     * ventana desde el anterior (no anulado): marcar dos veces el mismo
     * jugador en menos de esto es prácticamente imposible en fútbol.
     */
    private static final Duration VENTANA_DEDUPLICACION_GOL = Duration.ofSeconds(15);

    /** Tiempo durante el que se puede deshacer el último evento. */
    static final Duration VENTANA_DESHACER = Duration.ofMinutes(2);

    static final int AUTOR_TEXTO_MAXIMO = 60;
    static final String PROPIA_PUERTA = "p.p.";

    private final PartidoLiveEventoDao eventoDao;
    private final PartidoDao partidoDao;
    private final EquipoDao equipoDao;
    private final EquipoGestionDao equipoGestionDao;
    private final ConvocatoriaDao convocatoriaDao;
    private final ConvocatoriaJugadorDao convocatoriaJugadorDao;
    private final JustificacionFaltaPartidoDao justificacionDao;
    private final PartidoEstadisticaJugadorDao estadisticaJugadorDao;
    private final PartidoAlineacionDao alineacionDao;
    private final AvisoTarjetas avisoTarjetas;
    private final NotificacionAppService notificacionAppService;
    private final UsuarioAppService usuarioAppService;
    private final FcmPushService fcmPushService;
    private final Clock clock;
    private final TextosAvisos textos;

    /** Duración de cada parte según la modalidad del equipo (retransmision.minutos-parte.*). */
    @Value("${retransmision.minutos-parte.F11:45}")
    private int minutosParteF11 = 45;

    @Value("${retransmision.minutos-parte.F8:25}")
    private int minutosParteF8 = 25;

    @Value("${retransmision.minutos-parte.F5:20}")
    private int minutosParteF5 = 20;

    public PartidoEnVivoServiceImpl(
            PartidoLiveEventoDao eventoDao,
            PartidoDao partidoDao,
            EquipoDao equipoDao,
            EquipoGestionDao equipoGestionDao,
            ConvocatoriaDao convocatoriaDao,
            ConvocatoriaJugadorDao convocatoriaJugadorDao,
            JustificacionFaltaPartidoDao justificacionDao,
            PartidoEstadisticaJugadorDao estadisticaJugadorDao,
            PartidoAlineacionDao alineacionDao,
            AvisoTarjetas avisoTarjetas,
            NotificacionAppService notificacionAppService,
            UsuarioAppService usuarioAppService,
            FcmPushService fcmPushService,
            Clock clock,
            TextosAvisos textos) {

        this.textos = textos;

        this.eventoDao = eventoDao;
        this.partidoDao = partidoDao;
        this.equipoDao = equipoDao;
        this.equipoGestionDao = equipoGestionDao;
        this.convocatoriaDao = convocatoriaDao;
        this.convocatoriaJugadorDao = convocatoriaJugadorDao;
        this.justificacionDao = justificacionDao;
        this.estadisticaJugadorDao = estadisticaJugadorDao;
        this.alineacionDao = alineacionDao;
        this.avisoTarjetas = avisoTarjetas;
        this.notificacionAppService = notificacionAppService;
        this.usuarioAppService = usuarioAppService;
        this.fcmPushService = fcmPushService;
        this.clock = clock;
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    /*
     * TODO: quitar cuando la versión mínima de la app obligue a actualizar: las versiones antiguas aún mandan la
     * alineación como texto libre; las nuevas usan enviarAlineacion(usuarioId, partidoId, titulares, suplentes).
     */
    @Override
    public void enviarAlineacion(Long usuarioId, String onceInicial, String suplentes) {

        validarRolRetransmision(usuarioId);

        difundir(null, idioma -> new TextoDifusion(
                textos.texto(idioma, "directo.alineacion.titulo"),
                textos.texto(idioma, "directo.alineacion.texto", "once", onceInicial, "suplentes", suplentes)));
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarAlineacion(Long usuarioId, Long partidoId, List<Long> titulares,
            List<Long> suplentes, String formacion, boolean avisar) {

        validarRolRetransmision(usuarioId);

        bloquearPartido(partidoId);

        Partido partido = validarPartido(partidoId, true);

        List<Long> idsTitulares = titulares == null ? List.of() : titulares;
        List<Long> idsSuplentes = suplentes == null ? List.of() : suplentes;

        if (idsTitulares.isEmpty()) {
            throw new IllegalArgumentException("La alineación necesita al menos un titular");
        }

        Set<Long> vistos = new java.util.HashSet<>();

        for (Long id : java.util.stream.Stream.concat(idsTitulares.stream(), idsSuplentes.stream()).toList()) {

            if (id == null) {
                throw new IllegalArgumentException("Hay un jugador no válido en la alineación");
            }

            if (!vistos.add(id)) {
                throw new IllegalArgumentException("Un jugador no puede aparecer dos veces en la alineación");
            }
        }

        Map<Long, JugadorBasico> elegibles = elegibles(partido).jugadores().stream()
                .collect(Collectors.toMap(JugadorBasico::id, Function.identity()));

        if (!elegibles.keySet().containsAll(vistos)) {
            throw new IllegalArgumentException("Algún jugador no está entre los jugadores del partido");
        }

        int maximo = maximoTitulares(partido);

        if (idsTitulares.size() > maximo) {
            throw new IllegalArgumentException("Hay más titulares de los permitidos (máximo " + maximo + ")");
        }

        String formacionElegida = formacion == null || formacion.isBlank() ? null : formacion.trim();

        if (formacionElegida != null) {

            List<String> permitidas = Formaciones.permitidas(modalidad(partido));

            if (!permitidas.contains(formacionElegida)) {
                throw new IllegalArgumentException("La formación " + formacionElegida
                        + " no está permitida (admitidas: " + String.join(", ", permitidas) + ")");
            }

            int necesarios = Formaciones.titulares(formacionElegida);

            if (idsTitulares.size() != necesarios) {
                throw new IllegalArgumentException("La formación " + formacionElegida + " necesita " + necesarios
                        + " titulares (portero incluido) y hay " + idsTitulares.size());
            }
        }

        List<PartidoLiveEvento> eventos = eventoDao.obtenerNoAnuladosPorPartido(partidoId);

        // Los cambios dependen de la alineación guardada: cambiarla después los dejaría sin sentido.
        if (eventos.stream().anyMatch(e -> PartidoLiveEvento.CAMBIO.equals(e.getTipo()))) {
            throw new IllegalArgumentException("No se puede cambiar la alineación: ya hay cambios registrados");
        }

        // Reemplaza la anterior si se vuelve a enviar.
        alineacionDao.reemplazar(partidoId, formacionElegida, idsTitulares, idsSuplentes);

        if (avisar) {

            String once = nombresEnDirecto(idsTitulares, elegibles);
            String banquillo = nombresEnDirecto(idsSuplentes, elegibles);

            difundirTrasCommit(partidoId, idioma -> new TextoDifusion(
                    textos.texto(idioma, "directo.alineacion.titulo"),
                    banquillo.isEmpty()
                            ? textos.texto(idioma, "directo.alineacion.textoSinSuplentes", "once", once)
                            : textos.texto(idioma, "directo.alineacion.texto", "once", once, "suplentes", banquillo)));
        }

        logger.info("Alineación guardada: partidoId={}, titulares={}, suplentes={}, formacion={}, aviso={}", partidoId,
                idsTitulares.size(), idsSuplentes.size(), formacionElegida, avisar);

        return construirEstado(partido, eventos);
    }

    private static String nombresEnDirecto(List<Long> ids, Map<Long, JugadorBasico> jugadores) {
        return ids.stream().map(id -> jugadores.get(id).nombreEnDirecto()).collect(Collectors.joining(", "));
    }

    /** F11, F8, F5 o null (sin modalidad: se trata como F11). */
    private String modalidad(Partido partido) {

        Equipo equipo = equipoDao.obtenerEquipoPorId(partido.getEquipoId());

        return equipo == null ? null : equipo.getModalidad();
    }

    /** Titulares como mucho: los de la modalidad del equipo (F11 11, F8 8, F5 5). */
    private int maximoTitulares(Partido partido) {

        String modalidad = modalidad(partido);

        if ("F8".equals(modalidad)) {
            return 8;
        }

        return "F5".equals(modalidad) ? 5 : 11;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PartidoDisponible> obtenerPartidosDisponibles(Long usuarioId) {

        validarRolRetransmision(usuarioId);

        Equipo primerEquipo = equipoDao.obtenerEquipoPorNombre(EQUIPO_PRIMER_EQUIPO);

        if (primerEquipo == null) {
            return List.of();
        }

        LocalDate hoy = LocalDate.now(clock);

        return partidoDao.obtenerPorEquipoYRangoFechas(primerEquipo.getId(), hoy, hoy).stream()
                .filter(partido -> !partido.isCancelado() && !partido.isRivalRetirado())
                .sorted(Comparator
                        .comparing(Partido::getHora, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Partido::getId))
                .map(partido -> new PartidoDisponible(
                        partido.getId(), partido.getRival(), partido.getHora(), partido.getCampo(),
                        partido.isLocal(), aLocalDate(partido.getDia())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EstadoPartidoEnVivoResponse obtenerEstado(Long usuarioId, Long partidoId) {

        validarRolRetransmision(usuarioId);

        // Consultar el estado no exige que sea hoy: la pantalla puede seguir
        // abierta pasada la medianoche.
        Partido partido = validarPartido(partidoId, false);

        return construirEstado(partido, eventoDao.obtenerNoAnuladosPorPartido(partidoId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Convocado> obtenerConvocados(Long usuarioId, Long partidoId) {

        validarRolRetransmision(usuarioId);

        Partido partido = validarPartido(partidoId, false);

        Elegibles elegibles = elegibles(partido);

        return elegibles.jugadores().stream()
                .map(jugador -> new Convocado(jugador.id(), jugador.dorsal(), jugador.nombreCompleto(),
                        jugador.nombreCompleto(), jugador.nombreEnDirecto(), elegibles.origen()))
                .toList();
    }

    // ------------------------------------------------------------------
    // Eventos
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarInicioPartido(Long usuarioId, Long partidoId) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.INICIO, null, null, null);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarGolFavor(
            Long usuarioId, Long partidoId, Long jugadorId, String autorTexto, Integer minuto) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.GOL_FAVOR, jugadorId, autorTexto, minuto);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarGolContra(Long usuarioId, Long partidoId, Integer minuto, Integer dorsal) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.GOL_CONTRA, null, null, minuto, null, false, dorsal);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarDescanso(Long usuarioId, Long partidoId) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.DESCANSO, null, null, null);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarSegundaParte(Long usuarioId, Long partidoId) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.SEGUNDA_PARTE, null, null, null);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarFinalPartido(Long usuarioId, Long partidoId) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.FINAL, null, null, null);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarCambio(
            Long usuarioId, Long partidoId, Long jugadorSaleId, Long jugadorEntraId, Integer minuto) {
        return registrar(usuarioId, partidoId, PartidoLiveEvento.CAMBIO, jugadorSaleId, null, minuto, jugadorEntraId);
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse enviarTarjeta(
            Long usuarioId, Long partidoId, Long jugadorId, String color, Integer minuto, boolean rival,
            Integer dorsal) {

        String tipo = color == null ? "" : switch (color.trim().toUpperCase(Locale.ROOT)) {
            case "AMARILLA" -> PartidoLiveEvento.TARJETA_AMARILLA;
            case "ROJA" -> PartidoLiveEvento.TARJETA_ROJA;
            default -> "";
        };

        if (tipo.isEmpty()) {
            // Primero el rol: sin permiso no se dice nada del contenido.
            validarRolRetransmision(usuarioId);
            throw new IllegalArgumentException("El color de la tarjeta debe ser AMARILLA o ROJA");
        }

        return registrar(usuarioId, partidoId, tipo, jugadorId, null, minuto, null, rival, dorsal);
    }

    private EstadoPartidoEnVivoResponse registrar(
            Long usuarioId, Long partidoId, String tipo, Long jugadorId, String autorTexto, Integer minuto) {
        return registrar(usuarioId, partidoId, tipo, jugadorId, autorTexto, minuto, null, false, null);
    }

    private EstadoPartidoEnVivoResponse registrar(
            Long usuarioId, Long partidoId, String tipo, Long jugadorId, String autorTexto, Integer minuto,
            Long jugadorEntraId) {
        return registrar(usuarioId, partidoId, tipo, jugadorId, autorTexto, minuto, jugadorEntraId, false, null);
    }

    static final int DORSAL_MAXIMO = 99;

    private static Integer validarDorsal(Integer dorsal) {

        if (dorsal != null && (dorsal < 0 || dorsal > DORSAL_MAXIMO)) {
            throw new IllegalArgumentException("El dorsal debe estar entre 0 y " + DORSAL_MAXIMO);
        }

        return dorsal;
    }

    /*
     * Forma de lo que es del rival: el dorsal (0-99) solo en el gol del rival y en la tarjeta del rival; la tarjeta
     * del rival no lleva jugador nuestro. Se comprueba antes que nada para que un cuerpo mal formado no llegue a
     * la base de datos (sus CHECK lo rechazarían igual, pero con un error 500).
     */
    private static void validarRival(String tipo, Long jugadorId, boolean rival, Integer dorsal) {

        validarDorsal(dorsal);

        if (rival && !TarjetasEventos.esTarjeta(tipo)) {
            throw new IllegalArgumentException("Solo una tarjeta puede ser del rival");
        }

        if (rival && jugadorId != null) {
            throw new IllegalArgumentException("Una tarjeta del rival no lleva jugador: quita el jugadorId");
        }

        if (dorsal != null && !rival && !PartidoLiveEvento.GOL_CONTRA.equals(tipo)) {
            throw new IllegalArgumentException("El dorsal solo se admite en un gol del rival o en una tarjeta del rival");
        }
    }

    /*
     * Valida y registra un evento y lo difunde. Se bloquea la fila del partido
     * (FOR UPDATE) antes de leer los eventos, para que comprobar el orden y el
     * duplicado y crear el evento sea atómico también entre peticiones e
     * instancias distintas.
     */
    private EstadoPartidoEnVivoResponse registrar(
            Long usuarioId, Long partidoId, String tipo, Long jugadorId, String autorTexto, Integer minuto,
            Long jugadorEntraId, boolean rival, Integer dorsalRival) {

        validarRolRetransmision(usuarioId);

        validarRival(tipo, jugadorId, rival, dorsalRival);

        bloquearPartido(partidoId);

        Partido partido = validarPartido(partidoId, true);

        List<PartidoLiveEvento> eventos = new ArrayList<>(eventoDao.obtenerNoAnuladosPorPartido(partidoId));

        validarOrden(tipo, fase(eventos));

        LocalDateTime ahora = ahora();

        PartidoLiveEvento evento = new PartidoLiveEvento();
        evento.setPartidoId(partidoId);
        evento.setTipo(tipo);
        evento.setUsuarioAppId(usuarioId);
        evento.setFecha(ahora);

        if (PartidoLiveEvento.GOL_FAVOR.equals(tipo) || PartidoLiveEvento.GOL_CONTRA.equals(tipo)) {
            evento.setMinuto(minuto != null ? validarMinuto(minuto) : calcularMinuto(partido, eventos, ahora));
        }

        if (PartidoLiveEvento.GOL_CONTRA.equals(tipo)) {
            evento.setDorsalRival(dorsalRival);
        }

        if (PartidoLiveEvento.GOL_FAVOR.equals(tipo)) {

            resolverAutor(evento, partido, jugadorId, autorTexto);

            if (esReintentoDuplicadoDeGolFavor(eventos, evento, ahora)) {
                // Mismo gol reintentado: no se suma dos veces ni se vuelve a difundir.
                return construirEstado(partido, eventos);
            }
        }

        if (PartidoLiveEvento.CAMBIO.equals(tipo) || TarjetasEventos.esTarjeta(tipo)) {

            evento.setMinuto(minuto != null ? validarMinuto(minuto) : minutoPorDefecto(partido, eventos, ahora));
            evento.setJugadorId(jugadorId);
            evento.setJugadorEntraId(jugadorEntraId);
            evento.setRival(rival);
            evento.setDorsalRival(rival ? dorsalRival : null);

            if (esReintentoDuplicado(eventos, evento, ahora)) {
                // Mismo cambio o tarjeta reintentado (el push tardó): no se registra dos veces (una segunda
                // amarilla repetida expulsaría al jugador sin querer).
                return construirEstado(partido, eventos);
            }

            if (PartidoLiveEvento.CAMBIO.equals(tipo)) {
                validarCambio(partido, eventos, jugadorId, jugadorEntraId);
            } else if (!rival) {
                validarTarjeta(partido, eventos, jugadorId);
            }
        }

        if (PartidoLiveEvento.FINAL.equals(tipo)) {
            guardarResultado(partido, eventos, evento, usuarioId);
        }

        eventoDao.crear(evento);
        eventos.add(evento);

        Map<Long, JugadorBasico> jugadores = jugadoresDe(eventos);

        EstadoPartidoEnVivoResponse estado = construirEstado(partido, eventos, jugadores);

        difundirEvento(partido, evento, estado, eventos, jugadores);

        // Privacidad: sin autor ni nombres en el log.
        logger.info("Evento de directo: partidoId={}, tipo={}, marcador={}-{}",
                partidoId, tipo, estado.golesFavor(), estado.golesContra());

        return estado;
    }

    // ------------------------------------------------------------------
    // Cambios y tarjetas
    // ------------------------------------------------------------------

    /** Quién está en el campo según la alineación guardada y los eventos. */
    private record Campo(List<Long> titulares, List<Long> suplentes, List<Long> enElCampo,
            List<Long> suplentesDisponibles, List<Long> expulsados) {
    }

    private static Campo campo(List<AlineacionJugador> alineacion, List<PartidoLiveEvento> eventos) {

        List<Long> titulares = alineacion.stream().filter(AlineacionJugador::titular)
                .map(AlineacionJugador::jugadorId).toList();
        List<Long> suplentes = alineacion.stream().filter(a -> !a.titular())
                .map(AlineacionJugador::jugadorId).toList();

        Set<Long> enElCampo = new LinkedHashSet<>(titulares);
        Set<Long> entraron = new HashSet<>();

        for (PartidoLiveEvento evento : eventos) {

            if (PartidoLiveEvento.CAMBIO.equals(evento.getTipo())) {
                enElCampo.remove(evento.getJugadorId());
                enElCampo.add(evento.getJugadorEntraId());
                entraron.add(evento.getJugadorEntraId());
            }
        }

        Set<Long> expulsados = TarjetasEventos.expulsados(eventos);
        enElCampo.removeAll(expulsados);

        return new Campo(titulares, suplentes, List.copyOf(enElCampo),
                suplentes.stream().filter(id -> !entraron.contains(id)).toList(),
                alineacion.stream().map(AlineacionJugador::jugadorId).filter(expulsados::contains).toList());
    }

    /** El minuto de un cambio o tarjeta sin minuto: el calculado; en el descanso, el del descanso (fin de la 1.ª parte). */
    private Integer minutoPorDefecto(Partido partido, List<PartidoLiveEvento> eventos, LocalDateTime ahora) {

        Integer calculado = calcularMinuto(partido, eventos, ahora);

        if (calculado == null && EstadoPartidoEnVivoResponse.DESCANSO.equals(fase(eventos))) {
            return minutosDeParte(partido);
        }

        return calculado;
    }

    private void validarCambio(Partido partido, List<PartidoLiveEvento> eventos, Long sale, Long entra) {

        if (sale == null || entra == null) {
            throw new IllegalArgumentException("Indica quién sale y quién entra");
        }

        if (sale.equals(entra)) {
            throw new IllegalArgumentException("El jugador que sale y el que entra deben ser distintos");
        }

        List<AlineacionJugador> alineacion = alineacionDao.obtener(partido.getId());

        if (alineacion.isEmpty()) {

            Set<Long> elegibles = elegibles(partido).jugadores().stream().map(JugadorBasico::id)
                    .collect(Collectors.toSet());

            if (!elegibles.contains(sale) || !elegibles.contains(entra)) {
                throw new IllegalArgumentException("Algún jugador no está entre los jugadores del partido");
            }

            return;
        }

        Campo campo = campo(alineacion, eventos);

        if (campo.expulsados().contains(sale)) {
            throw new IllegalArgumentException("El jugador que sale ya ha sido expulsado: no está en el campo");
        }

        if (!campo.enElCampo().contains(sale)) {
            throw new IllegalArgumentException("El jugador que sale no está en el campo");
        }

        if (!campo.suplentesDisponibles().contains(entra)) {
            throw new IllegalArgumentException("El jugador que entra debe ser un suplente que no haya entrado ya");
        }
    }

    private void validarTarjeta(Partido partido, List<PartidoLiveEvento> eventos, Long jugadorId) {

        if (jugadorId == null) {
            throw new IllegalArgumentException("Indica el jugador de la tarjeta");
        }

        boolean elegible = elegibles(partido).jugadores().stream().anyMatch(j -> j.id().equals(jugadorId));

        if (!elegible) {
            throw new IllegalArgumentException("El jugador no está entre los jugadores del partido");
        }

        if (TarjetasEventos.expulsados(eventos).contains(jugadorId)) {
            throw new IllegalArgumentException("El jugador ya ha sido expulsado");
        }
    }

    /*
     * Mismo tipo y mismos jugadores (o, en el rival, mismo dorsal) que el último evento igual, dentro de la ventana de
     * deduplicación. Dos tarjetas del rival sin dorsal seguidas en esa ventana son indistinguibles de un reintento.
     */
    private boolean esReintentoDuplicado(List<PartidoLiveEvento> eventos, PartidoLiveEvento nuevo, LocalDateTime ahora) {

        return eventos.stream()
                .filter(e -> e.getTipo().equals(nuevo.getTipo())
                        && Objects.equals(e.getJugadorId(), nuevo.getJugadorId())
                        && Objects.equals(e.getJugadorEntraId(), nuevo.getJugadorEntraId())
                        && e.isRival() == nuevo.isRival()
                        && Objects.equals(e.getDorsalRival(), nuevo.getDorsalRival()))
                .reduce((primero, segundo) -> segundo)
                .filter(ultimo -> ahora.isBefore(ultimo.getFecha().plus(VENTANA_DEDUPLICACION_GOL)))
                .isPresent();
    }

    /*
     * Un cambio solo se deshace si el que entró sigue como estaba: si ya ha salido o tiene algún evento posterior
     * (gol, tarjeta...), deshacerlo dejaría el partido incoherente.
     */
    private static void validarDeshacerCambio(PartidoLiveEvento cambio, List<PartidoLiveEvento> eventos) {

        Long entra = cambio.getJugadorEntraId();
        boolean posterior = false;

        for (PartidoLiveEvento evento : eventos) {

            if (evento.getId().equals(cambio.getId())) {
                posterior = true;
                continue;
            }

            if (!posterior) {
                continue;
            }

            if (PartidoLiveEvento.CAMBIO.equals(evento.getTipo()) && entra.equals(evento.getJugadorId())) {
                throw new IllegalArgumentException(
                        "No se puede deshacer el cambio: el jugador que entró ya ha salido del campo");
            }

            if (entra.equals(evento.getJugadorId()) || entra.equals(evento.getJugadorEntraId())) {
                throw new IllegalArgumentException(
                        "No se puede deshacer el cambio: el jugador que entró ya tiene un evento posterior");
            }
        }
    }

    // ------------------------------------------------------------------
    // Minuto del gol
    // ------------------------------------------------------------------

    static final int MINUTO_MAXIMO = 150;

    private static int validarMinuto(Integer minuto) {

        if (minuto == null || minuto < 0 || minuto > MINUTO_MAXIMO) {
            throw new IllegalArgumentException("El minuto debe estar entre 0 y " + MINUTO_MAXIMO);
        }

        return minuto;
    }

    /** Duración de una parte según la modalidad del equipo (F11 por defecto). */
    private int minutosDeParte(Partido partido) {

        return RelojDirecto.minutosParte(modalidad(partido), minutosParteF11, minutosParteF8, minutosParteF5);
    }

    /** La fecha del último INICIO (1.ª parte) o SEGUNDA_PARTE (2.ª parte) no anulado; null en otra fase. */
    private static LocalDateTime inicioParteEnCurso(List<PartidoLiveEvento> eventos, String fase) {

        String tipoInicio = EstadoPartidoEnVivoResponse.SEGUNDA_PARTE.equals(fase) ? PartidoLiveEvento.SEGUNDA_PARTE
                : EstadoPartidoEnVivoResponse.PRIMERA_PARTE.equals(fase) ? PartidoLiveEvento.INICIO : null;

        if (tipoInicio == null) {
            return null;
        }

        return eventos.stream()
                .filter(e -> tipoInicio.equals(e.getTipo()))
                .map(PartidoLiveEvento::getFecha)
                .reduce((primero, segundo) -> segundo)
                .orElse(null);
    }

    /**
     * El minuto del partido en {@code ahora}: en la 1.ª parte, los minutos cumplidos desde el INICIO
     * + 1; en la 2.ª, la duración de la parte + los cumplidos desde SEGUNDA_PARTE + 1. Si pasa de
     * la duración de la parte (añadido) se devuelve tal cual. Null antes del inicio, en el descanso
     * y tras el final.
     */
    private Integer calcularMinuto(Partido partido, List<PartidoLiveEvento> eventos, LocalDateTime ahora) {

        String fase = fase(eventos);

        boolean segunda = EstadoPartidoEnVivoResponse.SEGUNDA_PARTE.equals(fase);

        if (!segunda && !EstadoPartidoEnVivoResponse.PRIMERA_PARTE.equals(fase)) {
            return null;
        }

        String tipoInicio = segunda ? PartidoLiveEvento.SEGUNDA_PARTE : PartidoLiveEvento.INICIO;

        LocalDateTime inicio = eventos.stream()
                .filter(e -> tipoInicio.equals(e.getTipo()))
                .map(PartidoLiveEvento::getFecha)
                .reduce((primero, segundo) -> segundo)
                .orElse(null);

        if (inicio == null) {
            return null;
        }

        int cumplidos = (int) Math.max(0, Duration.between(inicio, ahora).toMinutes());

        return (segunda ? minutosDeParte(partido) : 0) + cumplidos + 1;
    }

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse corregirMinuto(Long usuarioId, Long partidoId, Long eventoId, Integer minuto) {

        validarRolRetransmision(usuarioId);

        bloquearPartido(partidoId);

        Partido partido = validarPartido(partidoId, true);

        validarMinuto(minuto);

        PartidoLiveEvento evento = eventoId == null ? null : eventoDao.obtenerPorId(eventoId);

        if (evento == null || !partidoId.equals(evento.getPartidoId())) {
            throw new IllegalArgumentException("El evento no existe en este partido");
        }

        if (evento.isAnulado()) {
            throw new IllegalArgumentException("El evento está anulado: no se puede corregir su minuto");
        }

        if (!PartidoLiveEvento.GOL_FAVOR.equals(evento.getTipo())
                && !PartidoLiveEvento.GOL_CONTRA.equals(evento.getTipo())
                && !PartidoLiveEvento.CAMBIO.equals(evento.getTipo())
                && !TarjetasEventos.esTarjeta(evento.getTipo())) {
            throw new IllegalArgumentException("Solo se puede corregir el minuto de un gol, un cambio o una tarjeta");
        }

        eventoDao.actualizarMinuto(eventoId, minuto);

        logger.info("Minuto de gol corregido: partidoId={}, eventoId={}", partidoId, eventoId);

        // Sin push: la corrección solo afecta a la retransmisión.
        return construirEstado(partido, eventoDao.obtenerNoAnuladosPorPartido(partidoId));
    }

    private static void validarOrden(String tipo, String fase) {

        boolean valido = switch (tipo) {
            case PartidoLiveEvento.INICIO -> EstadoPartidoEnVivoResponse.SIN_EMPEZAR.equals(fase);
            case PartidoLiveEvento.GOL_FAVOR, PartidoLiveEvento.GOL_CONTRA ->
                EstadoPartidoEnVivoResponse.PRIMERA_PARTE.equals(fase)
                        || EstadoPartidoEnVivoResponse.SEGUNDA_PARTE.equals(fase);
            case PartidoLiveEvento.CAMBIO, PartidoLiveEvento.TARJETA_AMARILLA, PartidoLiveEvento.TARJETA_ROJA ->
                EstadoPartidoEnVivoResponse.PRIMERA_PARTE.equals(fase)
                        || EstadoPartidoEnVivoResponse.DESCANSO.equals(fase)
                        || EstadoPartidoEnVivoResponse.SEGUNDA_PARTE.equals(fase);
            case PartidoLiveEvento.DESCANSO -> EstadoPartidoEnVivoResponse.PRIMERA_PARTE.equals(fase);
            case PartidoLiveEvento.SEGUNDA_PARTE -> EstadoPartidoEnVivoResponse.DESCANSO.equals(fase);
            case PartidoLiveEvento.FINAL -> !EstadoPartidoEnVivoResponse.SIN_EMPEZAR.equals(fase)
                    && !EstadoPartidoEnVivoResponse.FINAL.equals(fase);
            default -> false;
        };

        if (!valido) {
            throw new IllegalArgumentException(mensajeDeOrden(tipo, fase));
        }
    }

    private static String mensajeDeOrden(String tipo, String fase) {

        if (EstadoPartidoEnVivoResponse.FINAL.equals(fase)) {
            return "El partido ya ha terminado";
        }

        if (EstadoPartidoEnVivoResponse.SIN_EMPEZAR.equals(fase) && !PartidoLiveEvento.INICIO.equals(tipo)) {
            return "El partido todavía no ha empezado";
        }

        return switch (tipo) {
            case PartidoLiveEvento.INICIO -> "El partido ya ha empezado";
            case PartidoLiveEvento.GOL_FAVOR, PartidoLiveEvento.GOL_CONTRA ->
                "No se puede anotar un gol en este momento del partido";
            case PartidoLiveEvento.CAMBIO -> "No se puede hacer un cambio en este momento del partido";
            case PartidoLiveEvento.TARJETA_AMARILLA, PartidoLiveEvento.TARJETA_ROJA ->
                "No se puede mostrar una tarjeta en este momento del partido";
            case PartidoLiveEvento.DESCANSO -> "El descanso solo puede llegar durante la primera parte";
            case PartidoLiveEvento.SEGUNDA_PARTE -> "La segunda parte solo puede empezar tras el descanso";
            default -> "Evento no válido en este momento del partido";
        };
    }

    /*
     * Autor del gol a favor: un jugador de la lista de convocados, o un texto
     * ("Otro" o "p.p."), nunca los dos ni ninguno.
     */
    private void resolverAutor(PartidoLiveEvento evento, Partido partido, Long jugadorId, String autorTexto) {

        String texto = autorTexto == null ? null : autorTexto.trim();
        boolean hayTexto = texto != null && !texto.isEmpty();

        if (jugadorId != null && hayTexto) {
            throw new IllegalArgumentException("Indica el jugador o un texto, no los dos");
        }

        if (jugadorId == null && !hayTexto) {
            throw new IllegalArgumentException("El autor del gol es obligatorio");
        }

        if (jugadorId != null) {

            boolean convocado = elegibles(partido).jugadores().stream().anyMatch(j -> j.id().equals(jugadorId));

            if (!convocado) {
                throw new IllegalArgumentException("El jugador no está entre los convocados del partido");
            }

            evento.setJugadorId(jugadorId);
            return;
        }

        if (texto.length() > AUTOR_TEXTO_MAXIMO) {
            throw new IllegalArgumentException(
                    "El nombre del autor del gol es demasiado largo (máximo " + AUTOR_TEXTO_MAXIMO + " caracteres)");
        }

        evento.setAutorTexto(PROPIA_PUERTA.equalsIgnoreCase(texto) ? PROPIA_PUERTA : texto);
    }

    private boolean esReintentoDuplicadoDeGolFavor(
            List<PartidoLiveEvento> eventos, PartidoLiveEvento nuevo, LocalDateTime ahora) {

        String clave = claveAutor(nuevo);

        return eventos.stream()
                .filter(e -> PartidoLiveEvento.GOL_FAVOR.equals(e.getTipo()))
                .reduce((primero, segundo) -> segundo)
                .filter(ultimo -> clave.equals(claveAutor(ultimo)))
                .filter(ultimo -> ahora.isBefore(ultimo.getFecha().plus(VENTANA_DEDUPLICACION_GOL)))
                .isPresent();
    }

    private static String claveAutor(PartidoLiveEvento evento) {
        return evento.getJugadorId() != null
                ? "J" + evento.getJugadorId()
                : "T" + (evento.getAutorTexto() == null ? "" : evento.getAutorTexto().trim().toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------
    // Final: guarda el resultado
    // ------------------------------------------------------------------

    /*
     * Escribe el resultado en PARTIDOS y los goles por jugador. Se anota en el
     * evento lo que había antes, para poder deshacerlo sin pisar nada.
     */
    private void guardarResultado(
            Partido partido, List<PartidoLiveEvento> eventos, PartidoLiveEvento evento, Long usuarioId) {

        evento.setResultadoAnterior(partido.getResultado());
        evento.setGolesFavorAnterior(partido.getGolesFavor());
        evento.setGolesContraAnterior(partido.getGolesContra());
        evento.setAvisoAnterior(partido.isAvisoResultadoEnviado());

        int golesFavor = contar(eventos, PartidoLiveEvento.GOL_FAVOR);
        int golesContra = contar(eventos, PartidoLiveEvento.GOL_CONTRA);

        partido.setGolesFavor(golesFavor);
        partido.setGolesContra(golesContra);
        // Misma convención que el resto de la app: "goles Mutxamel-goles rival".
        partido.setResultado(golesFavor + "-" + golesContra);
        partido.setUsuarioActualizoId(usuarioId);
        // Con la misma fecha que el evento: así, al deshacer, se sabe si el
        // entrenador ha tocado el partido después.
        partido.setFechaActualizacion(Timestamp.valueOf(evento.getFecha()));

        partidoDao.actualizar(partido);
        partidoDao.marcarAvisoResultadoEnviado(partido.getId());

        /*
         * Goles por jugador, solo si el partido no tiene ninguna estadística:
         * nunca se sobrescribe lo que haya metido el entrenador. Los goles de
         * "Otro" y "p.p." cuentan en el marcador pero no aquí. Solo los equipos que
         * admiten estadísticas de jugador (F11) las registran.
         */
        /*
         * Y las tarjetas, igual: cada amarilla suma una amarilla y una roja la marca, como las mete el formulario de
         * estadísticas. Una expulsión por doble amarilla es 1 roja y 0 amarillas: sus dos amarillas no computan (ni
         * para las estadísticas ni para el ciclo de acumulación que usan los avisos de sanción).
         */
        Map<Long, PartidoEstadisticaJugador> porJugador = new LinkedHashMap<>();

        Set<Long> dobles = TarjetasEventos.dobles(eventos);
        Map<Long, Integer> amarillasQueCuentan = TarjetasEventos.amarillasQueCuentan(eventos);
        boolean hayTarjetas = false;

        for (PartidoLiveEvento hecho : eventos) {

            if (hecho.getJugadorId() == null) {
                continue;
            }

            boolean gol = PartidoLiveEvento.GOL_FAVOR.equals(hecho.getTipo());
            boolean amarilla = PartidoLiveEvento.TARJETA_AMARILLA.equals(hecho.getTipo());
            boolean roja = PartidoLiveEvento.TARJETA_ROJA.equals(hecho.getTipo()) || dobles.contains(hecho.getId());

            if (!gol && !amarilla && !roja) {
                continue;
            }

            PartidoEstadisticaJugador estadistica = porJugador.computeIfAbsent(hecho.getJugadorId(), id -> {
                PartidoEstadisticaJugador nueva = new PartidoEstadisticaJugador();
                nueva.setPartidoId(partido.getId());
                nueva.setJugadorId(id);
                nueva.setGoles(0);
                nueva.setAsistencias(0);
                nueva.setTarjetasAmarillas(0);
                nueva.setTarjetaRoja(false);
                return nueva;
            });

            if (gol) {
                estadistica.setGoles(estadistica.getGoles() + 1);
            }

            // Las amarillas de una doble amarilla no cuentan: ese jugador solo suma la roja.
            estadistica.setTarjetasAmarillas(amarillasQueCuentan.getOrDefault(hecho.getJugadorId(), 0));

            if (amarilla) {
                hayTarjetas = true;
            }

            if (roja) {
                estadistica.setTarjetaRoja(true);
                hayTarjetas = true;
            }
        }

        if (!porJugador.isEmpty() && equipoGestionDao.equipoAdmiteEstadisticas(partido.getEquipoId())
                && estadisticaJugadorDao.obtenerPorPartido(partido.getId()).isEmpty()) {

            // Lo acumulado ANTES de guardar, para avisar solo de lo que cambia (como al guardar estadísticas).
            Map<Long, Integer> amarillasAntes = hayTarjetas ? avisoTarjetas.amarillasAcumuladas(partido) : Map.of();

            for (PartidoEstadisticaJugador estadistica : porJugador.values()) {
                estadisticaJugadorDao.guardar(estadistica);
            }

            evento.setEstadisticasGuardadas(true);

            if (hayTarjetas) {
                avisoTarjetas.avisar(partido,
                        porJugador.values().stream()
                                .map(e -> new AvisoTarjetas.TarjetasJugador(e.getJugadorId(), e.isTarjetaRoja()))
                                .toList(),
                        amarillasAntes, avisoTarjetas.amarillasAcumuladas(partido), Map.of(), usuarioId);
            }
        }
    }

    // ------------------------------------------------------------------
    // Deshacer
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public EstadoPartidoEnVivoResponse deshacer(Long usuarioId, Long partidoId, Long eventoId) {

        validarRolRetransmision(usuarioId);

        bloquearPartido(partidoId);

        Partido partido = validarPartido(partidoId, false);

        PartidoLiveEvento evento = eventoId == null ? null : eventoDao.obtenerPorId(eventoId);

        if (evento == null || !partidoId.equals(evento.getPartidoId())) {
            throw new IllegalArgumentException("El evento no existe en este partido");
        }

        if (evento.isAnulado()) {
            throw new IllegalArgumentException("El evento ya estaba anulado");
        }

        if (PartidoLiveEvento.INICIO.equals(evento.getTipo())) {
            throw new IllegalArgumentException("El inicio del partido no se puede deshacer");
        }

        List<PartidoLiveEvento> eventos = new ArrayList<>(eventoDao.obtenerNoAnuladosPorPartido(partidoId));

        if (PartidoLiveEvento.CAMBIO.equals(evento.getTipo())) {
            validarDeshacerCambio(evento, eventos);
        }

        PartidoLiveEvento ultimo = eventos.isEmpty() ? null : eventos.get(eventos.size() - 1);

        if (ultimo == null || !ultimo.getId().equals(eventoId)) {
            throw new IllegalArgumentException("Solo se puede deshacer el último evento");
        }

        LocalDateTime ahora = ahora();

        if (ahora.isAfter(evento.getFecha().plus(VENTANA_DESHACER))) {
            throw new IllegalArgumentException("Ya han pasado los 2 minutos para deshacer este evento");
        }

        eventoDao.anular(eventoId, ahora);
        eventos.remove(eventos.size() - 1);

        if (PartidoLiveEvento.FINAL.equals(evento.getTipo())) {
            revertirFinal(partido, evento, usuarioId, ahora);
        }

        EstadoPartidoEnVivoResponse estado = construirEstado(partido, eventos);

        if (PartidoLiveEvento.GOL_FAVOR.equals(evento.getTipo())
                || PartidoLiveEvento.GOL_CONTRA.equals(evento.getTipo())) {

            String marcador = textoMarcador(partido, estado);

            difundirTrasCommit(partidoId, idioma -> new TextoDifusion(
                    textos.texto(idioma, "directo.golAnulado.titulo"),
                    textos.texto(idioma, "directo.golAnulado.texto", "marcador", marcador)));
        }

        logger.info("Evento de directo deshecho: partidoId={}, tipo={}", partidoId, evento.getTipo());

        return estado;
    }

    /*
     * Devuelve PARTIDOS a como estaba antes del final, salvo que el
     * entrenador ya lo haya modificado después (su FECHA_ACTUALIZACION ya no
     * es la del evento): en ese caso solo se anula el evento.
     */
    private void revertirFinal(Partido partido, PartidoLiveEvento evento, Long usuarioId, LocalDateTime ahora) {

        Partido actual = partidoDao.obtenerPorId(partido.getId());

        boolean intacto = actual != null
                && actual.getFechaActualizacion() != null
                && actual.getFechaActualizacion().toLocalDateTime().equals(evento.getFecha());

        if (!intacto) {
            logger.info("Final deshecho sin tocar el partido: ya lo había modificado otra persona. partidoId={}",
                    partido.getId());
            return;
        }

        actual.setGolesFavor(evento.getGolesFavorAnterior());
        actual.setGolesContra(evento.getGolesContraAnterior());
        actual.setResultado(evento.getResultadoAnterior());
        actual.setUsuarioActualizoId(usuarioId);
        actual.setFechaActualizacion(Timestamp.valueOf(ahora));

        partidoDao.actualizar(actual);
        partidoDao.actualizarAvisoResultadoEnviado(
                actual.getId(), Boolean.TRUE.equals(evento.getAvisoAnterior()));

        if (evento.isEstadisticasGuardadas()) {
            estadisticaJugadorDao.eliminarPorPartido(actual.getId());
        }
    }

    // ------------------------------------------------------------------
    // Estado
    // ------------------------------------------------------------------

    /** Los jugadores autores de los goles de los eventos, por id (una sola consulta). */
    private Map<Long, JugadorBasico> jugadoresDe(List<PartidoLiveEvento> eventos) {

        Set<Long> jugadorIds = eventos.stream()
                .flatMap(e -> java.util.stream.Stream.of(e.getJugadorId(), e.getJugadorEntraId()))
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<Long, JugadorBasico> jugadores = new HashMap<>();
        for (JugadorBasico jugador : eventoDao.obtenerJugadoresBasicos(jugadorIds)) {
            jugadores.put(jugador.id(), jugador);
        }

        return jugadores;
    }

    private EstadoPartidoEnVivoResponse construirEstado(Partido partido, List<PartidoLiveEvento> eventos) {
        return construirEstado(partido, eventos, jugadoresDe(eventos));
    }

    /*
     * Para quien retransmite: los autores salen con nombre y apellidos (así reconoce al jugador). Lo que sale hacia
     * fuera (push, portada) usa el nombre de retransmisión: ver autorEnDirecto.
     */
    private EstadoPartidoEnVivoResponse construirEstado(
            Partido partido, List<PartidoLiveEvento> eventos, Map<Long, JugadorBasico> jugadores) {

        Map<Long, String> nombres = new HashMap<>();
        jugadores.forEach((id, jugador) -> nombres.put(id, jugador.nombreCompleto()));

        List<EventoEnVivo> respuesta = new ArrayList<>();
        List<String> goleadores = new ArrayList<>();

        Set<Long> dobles = TarjetasEventos.dobles(eventos);

        for (PartidoLiveEvento evento : eventos) {

            String autor = autor(evento, nombres);

            respuesta.add(new EventoEnVivo(evento.getId(), evento.getTipo(), evento.getJugadorId(), autor,
                    evento.getFecha(), evento.getMinuto(), evento.getJugadorEntraId(),
                    evento.getJugadorEntraId() == null ? null : nombres.get(evento.getJugadorEntraId()),
                    dobles.contains(evento.getId()), evento.isRival(), evento.getDorsalRival()));

            if (PartidoLiveEvento.GOL_FAVOR.equals(evento.getTipo()) && autor != null) {
                goleadores.add(autor);
            }
        }

        PartidoLiveEvento ultimo = eventos.isEmpty() ? null : eventos.get(eventos.size() - 1);

        UltimoEventoDeshacible deshacible = null;

        if (ultimo != null && !PartidoLiveEvento.INICIO.equals(ultimo.getTipo())) {

            LocalDateTime expira = ultimo.getFecha().plus(VENTANA_DESHACER);
            LocalDateTime ahora = ahora();

            if (!ahora.isAfter(expira)) {
                // Con el reloj del servidor: el del móvil puede ir adelantado o atrasado.
                int segundos = (int) Math.ceil(Duration.between(ahora, expira).toMillis() / 1000.0);
                deshacible = new UltimoEventoDeshacible(ultimo.getId(), expira, Math.max(0, segundos));
            }
        }

        String fase = fase(eventos);

        // minutosDeParte consulta el equipo: solo cuando hay reloj.
        RelojPartido reloj = RelojDirecto.conReloj(fase)
                ? RelojDirecto.reloj(fase, inicioParteEnCurso(eventos, fase), minutosDeParte(partido), clock)
                : null;

        return new EstadoPartidoEnVivoResponse(
                partido.getId(),
                nombreRival(partido),
                partido.isLocal(),
                fase,
                contar(eventos, PartidoLiveEvento.GOL_FAVOR),
                contar(eventos, PartidoLiveEvento.GOL_CONTRA),
                goleadores,
                respuesta,
                deshacible,
                calcularMinuto(partido, eventos, ahora()),
                alineacionEnVivo(partido, eventos),
                TarjetasEventos.dorsalesRivalConAmarilla(eventos),
                reloj);
    }

    /** La alineación guardada y quién está en el campo; null si no se ha enviado ninguna. */
    private AlineacionEnVivo alineacionEnVivo(Partido partido, List<PartidoLiveEvento> eventos) {

        List<AlineacionJugador> alineacion = alineacionDao.obtener(partido.getId());

        if (alineacion.isEmpty()) {
            return null;
        }

        Campo campo = campo(alineacion, eventos);

        return new AlineacionEnVivo(alineacionDao.obtenerFormacion(partido.getId()), campo.titulares(),
                campo.suplentes(), campo.enElCampo(), campo.suplentesDisponibles(), campo.expulsados());
    }

    /** El autor del gol como sale hacia fuera: nombre de retransmisión del jugador o el texto libre ("Otro", "p.p."). */
    private static String autorEnDirecto(PartidoLiveEvento evento, Map<Long, JugadorBasico> jugadores) {

        if (evento.getJugadorId() != null) {
            JugadorBasico jugador = jugadores.get(evento.getJugadorId());
            return jugador == null ? null : jugador.nombreEnDirecto();
        }

        return evento.getAutorTexto();
    }

    private static String autor(PartidoLiveEvento evento, Map<Long, String> nombres) {

        if (evento.getJugadorId() != null) {
            return nombres.get(evento.getJugadorId());
        }

        return evento.getAutorTexto();
    }

    /** La fase la marca el último evento que no es un gol. */
    static String fase(List<PartidoLiveEvento> eventos) {

        String fase = EstadoPartidoEnVivoResponse.SIN_EMPEZAR;

        for (PartidoLiveEvento evento : eventos) {
            switch (evento.getTipo()) {
                case PartidoLiveEvento.INICIO -> fase = EstadoPartidoEnVivoResponse.PRIMERA_PARTE;
                case PartidoLiveEvento.DESCANSO -> fase = EstadoPartidoEnVivoResponse.DESCANSO;
                case PartidoLiveEvento.SEGUNDA_PARTE -> fase = EstadoPartidoEnVivoResponse.SEGUNDA_PARTE;
                case PartidoLiveEvento.FINAL -> fase = EstadoPartidoEnVivoResponse.FINAL;
                default -> {
                    // los goles no cambian la fase
                }
            }
        }

        return fase;
    }

    private static int contar(List<PartidoLiveEvento> eventos, String tipo) {
        return (int) eventos.stream().filter(e -> tipo.equals(e.getTipo())).count();
    }

    // ------------------------------------------------------------------
    // Difusión
    // ------------------------------------------------------------------

    private void difundirEvento(Partido partido, PartidoLiveEvento evento, EstadoPartidoEnVivoResponse estado,
            List<PartidoLiveEvento> eventos, Map<Long, JugadorBasico> jugadores) {

        String rival = nombreRival(partido);
        String marcador = textoMarcador(partido, estado);

        switch (evento.getTipo()) {
            case PartidoLiveEvento.INICIO ->
                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.inicio.titulo"),
                        textos.texto(idioma, "directo.inicio.texto", "rival", rival)));
            case PartidoLiveEvento.GOL_FAVOR -> {
                String autor = autorEnDirecto(evento, jugadores);

                Integer minuto = evento.getMinuto();

                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.gol.titulo"),
                        minuto == null
                                ? textos.texto(idioma, "directo.gol.textoSinMinuto",
                                        "autor", textoAutor(idioma, autor), "marcador", marcador)
                                : textos.texto(idioma, "directo.gol.texto",
                                        "autor", textoAutor(idioma, autor), "minuto", String.valueOf(minuto),
                                        "marcador", marcador)));
            }
            case PartidoLiveEvento.GOL_CONTRA -> {
                Integer minuto = evento.getMinuto();
                Integer dorsal = evento.getDorsalRival();

                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.golContra.titulo"),
                        textoGolContra(idioma, minuto, dorsal, marcador)));
            }
            case PartidoLiveEvento.DESCANSO ->
                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.descanso.titulo"),
                        textos.texto(idioma, "directo.descanso.texto", "marcador", marcador)));
            case PartidoLiveEvento.SEGUNDA_PARTE ->
                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.segundaParte.titulo"),
                        textos.texto(idioma, "directo.segundaParte.texto", "rival", rival)));
            case PartidoLiveEvento.FINAL -> {
                List<String> autores = eventos.stream()
                        .filter(e -> PartidoLiveEvento.GOL_FAVOR.equals(e.getTipo()))
                        .map(e -> autorEnDirecto(e, jugadores))
                        .filter(a -> a != null)
                        .toList();

                difundirTrasCommit(partido.getId(), idioma -> new TextoDifusion(
                        textos.texto(idioma, "directo.final.titulo"),
                        textos.texto(idioma, "directo.final.texto",
                                "marcador", marcador,
                                "goleadores", autores.isEmpty()
                                        ? textos.texto(idioma, "directo.sinGoleadores")
                                        : autores.stream().map(a -> textoAutor(idioma, a))
                                                .collect(Collectors.joining(", ")))));
            }
            default -> {
                // sin difusión
            }
        }
    }

    /** El texto del aviso del gol del rival: con el dorsal del autor si se indicó, y con el minuto si lo hay. */
    private String textoGolContra(String idioma, Integer minuto, Integer dorsal, String marcador) {

        if (dorsal == null) {
            return minuto == null
                    ? textos.texto(idioma, "directo.golContra.textoSinMinuto", "marcador", marcador)
                    : textos.texto(idioma, "directo.golContra.texto",
                            "minuto", String.valueOf(minuto), "marcador", marcador);
        }

        return minuto == null
                ? textos.texto(idioma, "directo.golContra.textoDorsalSinMinuto",
                        "dorsal", String.valueOf(dorsal), "marcador", marcador)
                : textos.texto(idioma, "directo.golContra.textoDorsal",
                        "dorsal", String.valueOf(dorsal), "minuto", String.valueOf(minuto), "marcador", marcador);
    }

    private String textoAutor(String idioma, String autor) {

        if (autor == null || autor.isBlank()) {
            return textos.texto(idioma, "directo.golSinAutor");
        }

        return PROPIA_PUERTA.equals(autor) ? textos.texto(idioma, "directo.golPropiaPuerta") : autor;
    }

    /** "Mutxamel C.F. 2 - 1 Rival": no cambia con el idioma. */
    private String textoMarcador(Partido partido, EstadoPartidoEnVivoResponse estado) {
        return "Mutxamel C.F. " + estado.golesFavor() + " - " + estado.golesContra() + " " + nombreRival(partido);
    }

    /*
     * Difunde cuando la transacción ya ha confirmado el evento (para no avisar
     * de algo que luego se revierte); sin transacción, al momento.
     */
    private void difundirTrasCommit(Long partidoId, Function<String, TextoDifusion> texto) {

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    difundir(partidoId, texto);
                }
            });

        } else {

            difundir(partidoId, texto);
        }
    }

    /**
     * Envía el aviso por los dos canales: a los usuarios con cuenta (por dispositivo, vía NotificacionAppService, cada
     * uno en su idioma) y a los topics de FCM de resultados (suscripción anónima sin cuenta), uno por idioma. La app
     * se encarga de que un usuario con cuenta no reciba el aviso dos veces.
     */
    private void difundir(Long partidoId, Function<String, TextoDifusion> texto) {

        // Con partido, el aviso abre su ficha en la app; el aviso antiguo de alineación por texto no lo lleva.
        Map<String, String> datos = datosAviso(partidoId);

        notificacionAppService.difundirATodos(TIPO_PUSH, texto, partidoId, datos);

        for (String idioma : IdiomaApp.TODOS) {
            TextoDifusion t = texto.apply(idioma);
            fcmPushService.enviarATopic(TOPIC_RESULTADOS + "_" + idioma, t.titulo(), t.mensaje(), datos);

            // "Seguir este partido": quien no tiene activados los resultados se suscribe a este partido solo.
            if (partidoId != null) {
                fcmPushService.enviarATopic(topicPartido(partidoId, idioma), t.titulo(), t.mensaje(), datos);
            }
        }

        // TODO: quitar el topic antiguo "resultados" cuando la versión mínima de la app obligue a actualizar (las
        // versiones que aún no se suscriben por idioma solo escuchan este, y lo reciben en castellano).
        TextoDifusion castellano = texto.apply(IdiomaApp.ES);
        fcmPushService.enviarATopic(TOPIC_RESULTADOS, castellano.titulo(), castellano.mensaje(), datos);
    }

    /** Topic de FCM de un partido en un idioma: {@code partido_{partidoId}_{idioma}}. */
    static String topicPartido(Long partidoId, String idioma) {
        return "partido_" + partidoId + "_" + idioma;
    }

    /** Data del push de un aviso del directo: tipo RESULTADO y, si hay partido, la pantalla y el partido a abrir. */
    private static Map<String, String> datosAviso(Long partidoId) {

        if (partidoId == null) {
            return Map.of();
        }

        return Map.of("tipo", TIPO_PUSH, "pantalla", "FICHA_PARTIDO", "partidoId", partidoId.toString());
    }

    // ------------------------------------------------------------------
    // Validaciones y utilidades
    // ------------------------------------------------------------------

    private void validarRolRetransmision(Long usuarioId) {

        if (usuarioId == null || !(usuarioAppService.tieneRol(usuarioId.intValue(), "RETRANSMISION")
                || usuarioAppService.tieneRol(usuarioId.intValue(), "ADMIN_APP"))) {

            throw new SecurityException(
                    "No tienes permiso para enviar avisos del partido en directo");
        }
    }

    private void bloquearPartido(Long partidoId) {

        if (partidoId != null) {
            partidoDao.bloquearPorId(partidoId);
        }
    }

    /*
     * El partido debe existir y ser del Primer Equipo; para registrar eventos,
     * además, de hoy (hora de Madrid) y no estar cancelado.
     */
    private Partido validarPartido(Long partidoId, boolean paraRegistrar) {

        Partido partido = partidoId == null ? null : partidoDao.obtenerPorId(partidoId);

        if (partido == null) {
            throw new IllegalArgumentException("El partido no existe");
        }

        Equipo primerEquipo = equipoDao.obtenerEquipoPorNombre(EQUIPO_PRIMER_EQUIPO);

        if (primerEquipo == null || !primerEquipo.getId().equals(partido.getEquipoId())) {
            throw new IllegalArgumentException("El partido no es del Primer Equipo");
        }

        if (paraRegistrar) {

            if (partido.isCancelado()) {
                throw new IllegalArgumentException("El partido está cancelado");
            }

            // Rival retirado: el partido no se juega, no hay directo ni resultado
            if (partido.isRivalRetirado()) {
                throw new IllegalArgumentException(RivalRetirado.MENSAJE);
            }

            if (partido.getDia() == null || !aLocalDate(partido.getDia()).equals(LocalDate.now(clock))) {
                throw new IllegalArgumentException("El partido no es de hoy");
            }
        }

        return partido;
    }

    /** Los jugadores entre los que se elige autor o alineación y de dónde salen (ORIGEN_*). */
    private record Elegibles(String origen, List<JugadorBasico> jugadores) {
    }

    /*
     * Con convocatoria, los convocados efectivos: los del propio equipo y los invitados AUTORIZADOS, y de ellos, solo
     * quien no tiene una justificación de falta a ESTE partido (la ausencia justificada de la familia o la
     * desestimación de un invitado se guardan igual). Sin convocatoria, toda la plantilla activa del equipo.
     */
    private Elegibles elegibles(Partido partido) {

        Convocatoria convocatoria = convocatoriaDao.obtenerPorPartidoId(partido.getId());

        String origen;
        List<Long> ids;

        if (convocatoria != null) {

            Set<Long> justificados = justificacionDao.obtenerPorPartido(partido.getId()).stream()
                    .map(JustificacionFaltaPartido::getJugadorId)
                    .collect(Collectors.toSet());

            origen = EstadoPartidoEnVivoResponse.ORIGEN_CONVOCATORIA;
            ids = convocatoriaJugadorDao.obtenerPorConvocatoria(convocatoria.getId()).stream()
                    .filter(ConvocatoriaJugador::isConvocadoEfectivo)
                    .map(ConvocatoriaJugador::getJugadorId)
                    .filter(id -> !justificados.contains(id))
                    .toList();

        } else {

            origen = EstadoPartidoEnVivoResponse.ORIGEN_PLANTILLA;
            ids = equipoGestionDao.obtenerJugadoresPorEquipo(partido.getEquipoId());
        }

        List<JugadorBasico> jugadores = eventoDao.obtenerJugadoresBasicos(ids).stream()
                .sorted(Comparator
                        .comparing(JugadorBasico::dorsal, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(JugadorBasico::nombreCompleto, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new Elegibles(origen, jugadores);
    }

    private static String nombreRival(Partido partido) {
        return partido.getRival() != null ? partido.getRival() : "el rival";
    }

    /** Hora de Madrid, a la precisión de TIMESTAMP(6) para que ida y vuelta a la base de datos coincidan. */
    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static LocalDate aLocalDate(Date dia) {

        if (dia instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }

        return dia.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
