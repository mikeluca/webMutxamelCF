package com.mikedev.mutxamelcf.serviceimpl;

import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mikedev.mutxamelcf.dao.ActaFfccDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.JugadorDao;
import com.mikedev.mutxamelcf.dao.PartidoAlineacionDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoEstadisticaJugadorDao;
import com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao;
import com.mikedev.mutxamelcf.dao.TemporadaDao;
import com.mikedev.mutxamelcf.model.ActaFfcv;
import com.mikedev.mutxamelcf.model.ActaFfcv.CambioActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.GolActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.JugadorActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.LadoActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TarjetaActa;
import com.mikedev.mutxamelcf.model.ActaFfcv.TipoTarjeta;
import com.mikedev.mutxamelcf.model.AlineacionJugador;
import com.mikedev.mutxamelcf.model.ConfirmarActaRequest;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.Jugador;
import com.mikedev.mutxamelcf.model.JugadorBasico;
import com.mikedev.mutxamelcf.model.JugadorInvitable;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.PartidoEstadisticaJugador;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.Diferencias;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.EventoActaVista;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.JugadorActaVista;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.OpcionJugador;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa.PartidoActa;
import com.mikedev.mutxamelcf.model.ResultadoImportacionActa;
import com.mikedev.mutxamelcf.model.RivalRetirado;
import com.mikedev.mutxamelcf.model.Temporada;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;
import com.mikedev.mutxamelcf.service.ImportacionActaFfccService;
import com.mikedev.mutxamelcf.service.InvitadosService;
import com.mikedev.mutxamelcf.service.SuspensionPartidoService;

@Service
public class ImportacionActaFfccServiceImpl implements ImportacionActaFfccService {

    private static final Logger logger = LoggerFactory.getLogger(ImportacionActaFfccServiceImpl.class);

    /** Los eventos que el acta sustituye. INICIO, DESCANSO, SEGUNDA_PARTE y FINAL se conservan. */
    private static final Set<String> TIPOS_SUSTITUIDOS = Set.of(PartidoLiveEvento.GOL_FAVOR,
            PartidoLiveEvento.GOL_CONTRA, PartidoLiveEvento.CAMBIO, PartidoLiveEvento.TARJETA_AMARILLA,
            PartidoLiveEvento.TARJETA_ROJA);

    private static final int DIAS_CANDIDATOS = 7;

    private static final Pattern NO_ALFANUMERICO = Pattern.compile("[^A-Z0-9]+");
    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");

    private final EquipoDao equipoDao;
    private final TemporadaDao temporadaDao;
    private final PartidoDao partidoDao;
    private final ActaFfccDao actaDao;
    private final JugadorDao jugadorDao;
    private final InvitadosService invitadosService;
    private final PartidoLiveEventoDao eventoDao;
    private final PartidoAlineacionDao alineacionDao;
    private final PartidoEstadisticaJugadorDao estadisticaDao;
    private final EquipoGestionDao equipoGestionDao;
    private final EstadisticasPublicasService estadisticasPublicas;
    private final Clock clock;

    /** Opcional: sin el un suspendido no deja de estarlo al importar su acta. */
    private SuspensionPartidoService suspensionService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSuspensionService(SuspensionPartidoService suspensionService) {
        this.suspensionService = suspensionService;
    }

    /** Nombres de EQUIPO cuyos partidos admiten importar el acta, separados por comas. */
    @Value("${actas.ffcv.equipos:Primer Equipo}")
    private String nombresEquipos = "Primer Equipo";

    public ImportacionActaFfccServiceImpl(EquipoDao equipoDao, TemporadaDao temporadaDao, PartidoDao partidoDao,
            ActaFfccDao actaDao, JugadorDao jugadorDao, InvitadosService invitadosService,
            PartidoLiveEventoDao eventoDao, PartidoAlineacionDao alineacionDao,
            PartidoEstadisticaJugadorDao estadisticaDao, EquipoGestionDao equipoGestionDao,
            EstadisticasPublicasService estadisticasPublicas, Clock clock) {

        this.equipoDao = equipoDao;
        this.temporadaDao = temporadaDao;
        this.partidoDao = partidoDao;
        this.actaDao = actaDao;
        this.jugadorDao = jugadorDao;
        this.invitadosService = invitadosService;
        this.eventoDao = eventoDao;
        this.alineacionDao = alineacionDao;
        this.estadisticaDao = estadisticaDao;
        this.equipoGestionDao = equipoGestionDao;
        this.estadisticasPublicas = estadisticasPublicas;
        this.clock = clock;
    }

    // ------------------------------------------------------------------
    // Vista previa
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public PrevisualizacionActa previsualizar(byte[] archivo) {
        return previsualizar(ActaFfccParser.parsear(archivo), null);
    }

    @Override
    @Transactional(readOnly = true)
    public PrevisualizacionActa previsualizar(ActaFfcv acta, Long partidoId) {

        validarActa(acta);

        return construirVista(analizar(acta, partidoId));
    }

    // ------------------------------------------------------------------
    // Análisis (lo comparten la vista previa y la confirmación)
    // ------------------------------------------------------------------

    /** Qué tipo de hecho es una línea de la cronología. */
    private enum Tipo {
        GOL, PENALTI, CAMBIO, AMARILLA, SEGUNDA_AMARILLA, ROJA
    }

    /**
     * Un hecho del acta de cualquiera de los dos equipos. {@code codigo} es el jugador (el que marca, el que sale o el
     * expedientado); {@code codigoEntra}, solo en un cambio, el que entra.
     */
    private record Hecho(int minuto, Integer adicional, Tipo tipo, boolean rival, long codigo, String nombre,
            Integer dorsal, long codigoEntra, String nombreEntra, Integer dorsalEntra) {
    }

    /** Un hecho llevado a evento (o por qué no se puede guardar). */
    private record Plan(Hecho hecho, PartidoLiveEvento evento, String motivoNoSeGuarda) {

        boolean seGuarda() {
            return evento != null;
        }
    }

    private record Candidato(Long id, String nombre, Integer dorsal, boolean invitado, String clave, String tokens) {
    }

    private record Analisis(
            ActaFfcv acta,
            Partido partido,
            Equipo equipo,
            List<Partido> candidatos,
            boolean nuestroLocal,
            LadoActa nuestro,
            LadoActa rival,
            List<Hecho> hechos,
            List<JugadorActaVista> jugadores,
            List<OpcionJugador> opciones,
            List<PartidoLiveEvento> previos,
            List<String> avisos,
            List<String> errores,
            Map<Long, JugadorBasico> nombres) {
    }

    private Analisis analizar(ActaFfcv acta, Long partidoElegido) {

        List<String> errores = new ArrayList<>();
        List<String> avisos = new ArrayList<>(acta.avisos() == null ? List.of() : acta.avisos());

        // Un acta suspendida no se importa, pero ya no es un error sin salida: la vista previa ofrece marcar el partido como
        // suspendido (puedeMarcarSuspendido).
        if (acta.suspendido()) {
            avisos.add("El partido figura como suspendido en el acta: no se importa el acta");
        }

        if (!acta.cerrada()) {
            avisos.add("El acta todavía no está cerrada por el árbitro: los datos pueden cambiar");
        }

        // Nuestro lado: el club cuyo nombre normalizado empieza por MUTXAMEL.
        boolean nuestroLocal = esMutxamel(acta.local().equipo());

        if (!nuestroLocal && !esMutxamel(acta.visitante().equipo())) {
            errores.add("Este acta no es de un partido del Mutxamel");
        }

        LadoActa nuestro = nuestroLocal ? acta.local() : acta.visitante();
        LadoActa rival = nuestroLocal ? acta.visitante() : acta.local();

        // Qué partido.
        List<Equipo> equipos = equiposConActa();
        Partido partido = null;
        Equipo equipo = null;
        List<Partido> candidatos = List.of();

        if (errores.isEmpty() && equipos.isEmpty()) {
            errores.add("No hay ningún equipo configurado para importar actas (actas.ffcv.equipos)");
        }

        if (errores.isEmpty()) {

            Temporada temporada = temporadaDao.obtenerTemporadaActiva();

            if (temporada == null) {
                errores.add("No hay temporada activa");
            } else if (!dentroDeTemporada(temporada, acta.fechaLocal())) {
                errores.add("La fecha del acta (" + acta.fechaLocal() + ") no es de la temporada activa");
            }
        }

        if (errores.isEmpty()) {

            Map<Long, Equipo> equipoDe = new HashMap<>();
            List<Partido> delDia = new ArrayList<>();
            List<Partido> cercanos = new ArrayList<>();

            for (Equipo e : equipos) {
                for (Partido p : partidoDao.obtenerPorEquipoYRangoFechas(e.getId(),
                        acta.fechaLocal().minusDays(DIAS_CANDIDATOS), acta.fechaLocal().plusDays(DIAS_CANDIDATOS))) {

                    equipoDe.put(p.getId(), e);
                    cercanos.add(p);

                    if (aLocalDate(p).equals(acta.fechaLocal())) {
                        delDia.add(p);
                    }
                }
            }

            candidatos = cercanos;

            if (partidoElegido != null) {

                partido = cercanos.stream().filter(p -> partidoElegido.equals(p.getId())).findFirst().orElse(null);

                if (partido == null) {
                    errores.add("El partido elegido no es de los equipos ni de las fechas del acta");
                }

            } else if (delDia.size() == 1) {
                partido = delDia.get(0);
            } else if (delDia.size() > 1 && acta.jornada() != null) {

                List<Partido> deLaJornada = delDia.stream().filter(p -> acta.jornada().equals(p.getJornada())).toList();

                if (deLaJornada.size() == 1) {
                    partido = deLaJornada.get(0);
                }
            }

            if (partido != null) {

                equipo = equipoDe.get(partido.getId());

                if (partido.isCancelado()) {
                    errores.add("El partido está cancelado");
                }

                if (RivalRetirado.es(partido.getRival())) {
                    errores.add(RivalRetirado.MENSAJE);
                }

                Long codactaDelPartido = actaDao.codactaDelPartido(partido.getId());

                if (codactaDelPartido != null && codactaDelPartido != acta.codacta()) {
                    errores.add("El partido ya tiene importada otra acta (" + codactaDelPartido + ")");
                }

                Long otro = actaDao.partidoConCodacta(acta.codacta());

                if (otro != null && !otro.equals(partido.getId())) {
                    errores.add("Esta acta ya está importada en otro partido");
                }

                if (!rival.equipo().isBlank()
                        && !NombreClub.normalizar(rival.equipo()).equals(NombreClub.normalizar(partido.getRival()))) {
                    avisos.add("El rival del acta (" + rival.equipo().trim() + ") no coincide con el del partido ("
                            + partido.getRival() + "): comprueba que es el partido correcto");
                }
            }
        }

        // Jugadores, hechos y lo que el partido tenía.
        List<Hecho> hechos = hechos(acta, nuestro, rival);
        List<OpcionJugador> opciones = new ArrayList<>();
        List<JugadorActaVista> jugadores = new ArrayList<>();
        List<PartidoLiveEvento> previos = List.of();
        Map<Long, JugadorBasico> nombres = new HashMap<>();

        if (partido != null && equipo != null) {

            jugadores = emparejar(nuestro, equipo.getId(), opciones);
            previos = eventoDao.obtenerNoAnuladosPorPartido(partido.getId()).stream()
                    .filter(e -> TIPOS_SUSTITUIDOS.contains(e.getTipo())).toList();

            Set<Long> ids = new LinkedHashSet<>();

            for (PartidoLiveEvento e : previos) {
                if (e.getJugadorId() != null) {
                    ids.add(e.getJugadorId());
                }
                if (e.getJugadorEntraId() != null) {
                    ids.add(e.getJugadorEntraId());
                }
            }

            alineacionDao.obtener(partido.getId()).forEach(a -> ids.add(a.jugadorId()));

            for (JugadorActaVista j : jugadores) {
                if (j.jugadorId() != null) {
                    ids.add(j.jugadorId());
                }
            }

            eventoDao.obtenerJugadoresBasicos(ids).forEach(j -> nombres.put(j.id(), j));
        }

        return new Analisis(acta, partido, equipo, candidatos, nuestroLocal, nuestro, rival, hechos, jugadores,
                opciones, previos, avisos, errores, nombres);
    }

    // ------------------------------------------------------------------
    // Qué equipos, qué lado, qué fecha
    // ------------------------------------------------------------------

    private List<Equipo> equiposConActa() {

        List<Equipo> equipos = new ArrayList<>();
        Set<Long> vistos = new HashSet<>();

        for (String nombre : nombresEquipos == null ? new String[0] : nombresEquipos.split(",")) {

            if (nombre.isBlank()) {
                continue;
            }

            Equipo equipo = equipoDao.obtenerEquipoPorNombre(nombre.trim());

            if (equipo != null && equipo.getId() != null && vistos.add(equipo.getId())) {
                equipos.add(equipo);
            }
        }

        return equipos;
    }

    private static boolean esMutxamel(String nombre) {
        return NombreClub.normalizar(nombre).startsWith("MUTXAMEL");
    }

    private static LocalDate aLocalDate(Partido partido) {
        return new java.sql.Date(partido.getDia().getTime()).toLocalDate();
    }

    private static boolean dentroDeTemporada(Temporada temporada, LocalDate fecha) {

        if (temporada.getFechaInicio() != null
                && fecha.isBefore(new java.sql.Date(temporada.getFechaInicio().getTime()).toLocalDate())) {
            return false;
        }

        return temporada.getFechaFin() == null
                || !fecha.isAfter(new java.sql.Date(temporada.getFechaFin().getTime()).toLocalDate());
    }

    private static void validarActa(ActaFfcv acta) {

        if (acta == null || acta.codacta() <= 0 || acta.local() == null || acta.visitante() == null
                || acta.fecha() == null) {
            throw new IllegalArgumentException("No hay un acta que importar");
        }

        try {
            acta.fechaLocal();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("El acta no trae una fecha válida");
        }

        for (LadoActa lado : List.of(acta.local(), acta.visitante())) {

            if (lado.equipo() == null || lado.jugadores() == null || lado.goleadores() == null
                    || lado.cambios() == null || lado.tarjetas() == null || lado.jugadores().size() > 100
                    || lado.goleadores().size() > 100 || lado.cambios().size() > 100 || lado.tarjetas().size() > 100) {
                throw new IllegalArgumentException("El acta no es válida");
            }
        }
    }

    // ------------------------------------------------------------------
    // Cronología
    // ------------------------------------------------------------------

    private static List<Hecho> hechos(ActaFfcv acta, LadoActa nuestro, LadoActa rival) {

        List<Hecho> goles = new ArrayList<>();
        List<Hecho> cambios = new ArrayList<>();
        List<Hecho> tarjetas = new ArrayList<>();

        for (boolean esRival : new boolean[] { false, true }) {

            LadoActa lado = esRival ? rival : nuestro;
            Map<Long, JugadorActa> porCodigo = new HashMap<>();
            lado.jugadores().forEach(j -> porCodigo.put(j.codigo(), j));

            for (GolActa g : lado.goleadores()) {
                goles.add(new Hecho(g.minuto(), null, g.penalti() ? Tipo.PENALTI : Tipo.GOL, esRival, g.codigo(),
                        g.nombre(), dorsalDe(porCodigo, g.codigo()), 0, null, null));
            }

            for (CambioActa c : lado.cambios()) {
                cambios.add(new Hecho(c.minuto(), null, Tipo.CAMBIO, esRival, c.codigoSale(), c.nombreSale(),
                        c.dorsalSale(), c.codigoEntra(), c.nombreEntra(), c.dorsalEntra()));
            }

            for (TarjetaActa t : lado.tarjetas()) {
                Tipo tipo = switch (t.tipo()) {
                    case AMARILLA -> Tipo.AMARILLA;
                    case SEGUNDA_AMARILLA -> Tipo.SEGUNDA_AMARILLA;
                    case ROJA -> Tipo.ROJA;
                };
                tarjetas.add(new Hecho(t.minuto(), t.adicional(), tipo, esRival, t.codigo(), t.nombre(), t.dorsal(), 0,
                        null, null));
            }
        }

        List<Hecho> todos = new ArrayList<>(goles);
        todos.addAll(cambios);
        todos.addAll(tarjetas);
        // Estable: en el mismo minuto, primero los goles, luego los cambios y luego las tarjetas.
        todos.sort(Comparator.comparingInt(Hecho::minuto));

        return todos;
    }

    private static Integer dorsalDe(Map<Long, JugadorActa> porCodigo, long codigo) {

        JugadorActa j = porCodigo.get(codigo);

        return j == null ? null : j.dorsal();
    }

    /** Lleva cada hecho a un evento, con los jugadores ya decididos (código de la FFCV → id). */
    private List<Plan> planificar(Analisis a, Map<Long, Long> decididos) {

        List<Plan> planes = new ArrayList<>();

        for (Hecho h : a.hechos()) {

            PartidoLiveEvento e = new PartidoLiveEvento();
            e.setPartidoId(a.partido() == null ? null : a.partido().getId());
            e.setMinuto(Math.max(0, h.minuto()));
            e.setUsuarioAppId(null);
            e.setOrigen(PartidoLiveEvento.ORIGEN_ACTA_FFCV);

            switch (h.tipo()) {

                case GOL, PENALTI -> {

                    e.setPenalti(h.tipo() == Tipo.PENALTI);

                    if (h.rival()) {
                        e.setTipo(PartidoLiveEvento.GOL_CONTRA);
                        e.setDorsalRival(dorsalValido(h.dorsal()));
                    } else {
                        e.setTipo(PartidoLiveEvento.GOL_FAVOR);
                        Long jugador = decididos.get(h.codigo());

                        if (jugador != null) {
                            e.setJugadorId(jugador);
                        } else {
                            // Quien marcó no está en la base de datos: cuenta en el marcador, con su nombre.
                            e.setAutorTexto(recortar(h.nombre()));
                        }
                    }

                    planes.add(new Plan(h, e, null));
                }

                case CAMBIO -> {

                    if (h.rival()) {
                        planes.add(new Plan(h, null, "los cambios del rival no se guardan"));
                        break;
                    }

                    Long sale = decididos.get(h.codigo());
                    Long entra = decididos.get(h.codigoEntra());

                    if (sale == null || entra == null) {
                        planes.add(new Plan(h, null, "un jugador del cambio no está en la base de datos"));
                        break;
                    }

                    e.setTipo(PartidoLiveEvento.CAMBIO);
                    e.setJugadorId(sale);
                    e.setJugadorEntraId(entra);
                    planes.add(new Plan(h, e, null));
                }

                case AMARILLA, SEGUNDA_AMARILLA, ROJA -> {

                    e.setTipo(h.tipo() == Tipo.ROJA ? PartidoLiveEvento.TARJETA_ROJA
                            : PartidoLiveEvento.TARJETA_AMARILLA);

                    if (h.rival()) {
                        e.setRival(true);
                        e.setDorsalRival(dorsalValido(h.dorsal()));
                        planes.add(new Plan(h, e, null));
                        break;
                    }

                    Long jugador = decididos.get(h.codigo());

                    if (jugador == null) {
                        planes.add(new Plan(h, null, "el jugador no está en la base de datos"));
                        break;
                    }

                    e.setJugadorId(jugador);
                    planes.add(new Plan(h, e, null));
                }
            }
        }

        return planes;
    }

    private static Integer dorsalValido(Integer dorsal) {
        return dorsal != null && dorsal >= 0 && dorsal <= 99 ? dorsal : null;
    }

    private static String recortar(String texto) {

        String t = texto == null ? "" : texto.trim();

        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    // ------------------------------------------------------------------
    // Emparejar jugadores
    // ------------------------------------------------------------------

    private List<JugadorActaVista> emparejar(LadoActa nuestro, Long equipoId, List<OpcionJugador> opciones) {

        List<Candidato> pool = new ArrayList<>();
        Set<Long> enPool = new HashSet<>();

        for (Jugador j : jugadorDao.obtenerTodosPorEquipoId(equipoId)) {
            anadir(pool, enPool, j.getId(), j.getNombre(), j.getApellidos(), j.getDorsal(), false);
        }

        for (JugadorInvitable j : invitadosService.candidatosInvitables(equipoId)) {
            anadir(pool, enPool, j.id(), j.nombre(), j.apellidos(), j.dorsal(), true);
        }

        Map<Long, Long> porCodigo = actaDao.jugadoresPorCodigo(
                nuestro.jugadores().stream().map(JugadorActa::codigo).toList());

        // Quien ya tiene el código pero no está en el pool (otro equipo): también se ofrece.
        Set<Long> faltan = new LinkedHashSet<>(porCodigo.values());
        faltan.removeAll(enPool);

        for (JugadorBasico b : eventoDao.obtenerJugadoresBasicos(faltan)) {
            anadir(pool, enPool, b.id(), b.nombre(), b.apellidos(), b.dorsal(), true);
        }

        pool.sort(Comparator.comparing((Candidato c) -> c.dorsal() == null ? 999 : c.dorsal())
                .thenComparing(Candidato::nombre));
        pool.forEach(c -> opciones.add(new OpcionJugador(c.id(), c.nombre(), c.dorsal(), c.invitado())));

        List<JugadorActaVista> vistas = new ArrayList<>();

        for (JugadorActa j : nuestro.jugadores()) {

            Long id = porCodigo.get(j.codigo());

            if (id != null) {
                vistas.add(vista(j, id, "CODIGO", true));
                continue;
            }

            String clave = clave(j.nombre());
            String tokens = tokens(j.nombre());

            List<Candidato> coinciden = pool.stream()
                    .filter(c -> c.clave().equals(clave) || c.tokens().equals(tokens)).toList();

            if (coinciden.size() > 1 && j.dorsal() != null) {

                List<Candidato> conDorsal = coinciden.stream().filter(c -> j.dorsal().equals(c.dorsal())).toList();

                if (conDorsal.size() == 1) {
                    coinciden = conDorsal;
                }
            }

            if (coinciden.size() == 1) {

                Candidato c = coinciden.get(0);
                boolean mismoDorsal = j.dorsal() != null && j.dorsal().equals(c.dorsal());

                vistas.add(vista(j, c.id(), mismoDorsal ? "NOMBRE_DORSAL" : "NOMBRE", mismoDorsal));

            } else {
                vistas.add(vista(j, null, "NINGUNO", false));
            }
        }

        return vistas;
    }

    private static JugadorActaVista vista(JugadorActa j, Long id, String emparejamiento, boolean seguro) {
        return new JugadorActaVista(j.codigo(), j.dorsal(), j.nombre(), j.titular(), j.suplente(), id, emparejamiento,
                seguro);
    }

    private static void anadir(List<Candidato> pool, Set<Long> enPool, Long id, String nombre, String apellidos,
            Integer dorsal, boolean invitado) {

        if (id == null || !enPool.add(id)) {
            return;
        }

        String completo = (apellidos == null ? "" : apellidos) + " " + (nombre == null ? "" : nombre);

        pool.add(new Candidato(id, ((nombre == null ? "" : nombre) + " " + (apellidos == null ? "" : apellidos)).trim(),
                dorsal, invitado, clave(completo), tokens(completo)));
    }

    /** Mayúsculas, sin tildes ni signos y con los espacios colapsados: "Fernández Rodríguez, Juan" → "FERNANDEZ RODRIGUEZ JUAN". */
    static String clave(String nombre) {

        if (nombre == null) {
            return "";
        }

        String t = MARCAS.matcher(Normalizer.normalize(nombre, Normalizer.Form.NFD)).replaceAll("");
        t = NO_ALFANUMERICO.matcher(t.toUpperCase(Locale.ROOT)).replaceAll(" ");

        return t.trim();
    }

    /** Las palabras de la clave en orden alfabético: el nombre y los apellidos coinciden aunque vengan en otro orden. */
    static String tokens(String nombre) {

        String clave = clave(nombre);

        return clave.isEmpty() ? "" : String.join(" ", new TreeSet<>(Arrays.asList(clave.split(" "))));
    }

    // ------------------------------------------------------------------
    // Construir la vista previa
    // ------------------------------------------------------------------

    private PrevisualizacionActa construirVista(Analisis a) {

        ActaFfcv acta = a.acta();
        Partido partido = a.partido();

        PartidoActa partidoVista = null;

        if (partido != null && a.equipo() != null) {
            partidoVista = vistaPartido(partido, a.equipo(), partido.getId() != null && !a.previos().isEmpty());
        }

        List<PartidoActa> candidatos = new ArrayList<>();

        if (partido == null && a.errores().isEmpty()) {
            for (Partido p : a.candidatos()) {
                candidatos.add(vistaPartido(p, null, false));
            }
        }

        if (partido == null && a.errores().isEmpty()) {
            a.avisos().add("No se ha encontrado el partido de ese día: elige uno de la lista");
        }

        Map<Long, Long> propuestos = new HashMap<>();

        for (JugadorActaVista j : a.jugadores()) {
            if (j.jugadorId() != null) {
                propuestos.put(j.codigo(), j.jugadorId());
            }
        }

        List<Plan> planes = partido == null ? List.of() : planificar(a, propuestos);
        List<EventoActaVista> cronologia = new ArrayList<>();

        if (partido != null) {
            for (Plan p : planes) {
                cronologia.add(vistaEvento(p));
            }
        } else {
            // Sin partido también se enseña la cronología (con los jugadores sin emparejar).
            for (Plan p : planificarSinPartido(a)) {
                cronologia.add(vistaEvento(p));
            }
        }

        for (Plan p : planes) {
            if (!p.seGuarda()) {
                a.avisos().add("No se guardará: " + descripcion(p.hecho()) + " (" + p.motivoNoSeGuarda() + ")");
            }
        }

        Diferencias diferencias = partido == null ? new Diferencias(List.of(), List.of(), List.of(), List.of())
                : diferencias(a, planes);

        String resultado = acta.local().equipo().trim() + " " + acta.local().goles() + " - " + acta.visitante().goles()
                + " " + acta.visitante().equipo().trim();

        boolean puedeConfirmar = a.errores().isEmpty() && partido != null && !acta.suspendido();

        // Marcar el partido como suspendido (sin avisar a nadie): solo si es un partido que se puede suspender
        boolean puedeMarcarSuspendido = acta.suspendido() && a.errores().isEmpty() && partido != null
                && !partido.isCancelado() && !partido.isRivalRetirado() && !partido.isSuspendido()
                && !CriterioResultadoPartido.tieneResultado(partido);

        return new PrevisualizacionActa(acta, partidoVista, candidatos, a.nuestroLocal() ? "LOCAL" : "VISITANTE",
                a.equipo() == null ? null : a.equipo().getNombre(), a.rival().equipo().trim(), resultado,
                a.jugadores(), a.opciones(), cronologia, diferencias, a.avisos(), a.errores(), puedeConfirmar,
                puedeMarcarSuspendido);
    }

    private List<Plan> planificarSinPartido(Analisis a) {
        return planificar(a, Map.of());
    }

    private PartidoActa vistaPartido(Partido p, Equipo equipo, boolean tieneDirecto) {

        String resultado = p.getGolesFavor() != null && p.getGolesContra() != null
                ? p.getGolesFavor() + "-" + p.getGolesContra()
                : null;

        return new PartidoActa(p.getId(), equipo == null ? null : equipo.getNombre(), p.getRival(),
                aLocalDate(p).toString(), p.getHora(), p.getJornada(), resultado, tieneDirecto);
    }

    private EventoActaVista vistaEvento(Plan p) {

        Hecho h = p.hecho();

        return new EventoActaVista(h.minuto(), h.adicional(), h.tipo().name(), h.rival(), h.dorsal(),
                descripcion(h), p.seGuarda());
    }

    private static String descripcion(Hecho h) {

        String quien = (h.rival() ? "rival" : "Mutxamel") + (h.dorsal() == null ? "" : " (" + h.dorsal() + ")") + " "
                + h.nombre();

        return switch (h.tipo()) {
            case GOL -> "Gol · " + quien;
            case PENALTI -> "Gol de penalti · " + quien;
            case CAMBIO -> "Cambio " + (h.rival() ? "rival" : "Mutxamel") + " · entra "
                    + (h.dorsalEntra() == null ? "" : "(" + h.dorsalEntra() + ") ") + h.nombreEntra() + " por "
                    + (h.dorsal() == null ? "" : "(" + h.dorsal() + ") ") + h.nombre();
            case AMARILLA -> "Amarilla · " + quien;
            case SEGUNDA_AMARILLA -> "Segunda amarilla (expulsión) · " + quien;
            case ROJA -> "Roja directa · " + quien;
        };
    }

    // ------------------------------------------------------------------
    // Diferencias con lo que el partido ya tenía
    // ------------------------------------------------------------------

    private Diferencias diferencias(Analisis a, List<Plan> planes) {

        List<String> seAnularan = new ArrayList<>();
        List<String> nuevos = new ArrayList<>();
        List<String> cambiosDeMinuto = new ArrayList<>();
        List<String> alineacion = new ArrayList<>();

        // Lo que había, por clave (tipo, quién) → minutos.
        Map<String, List<Integer>> antes = new LinkedHashMap<>();

        for (PartidoLiveEvento e : a.previos()) {
            seAnularan.add(descripcionEvento(e, a.nombres()));
            antes.computeIfAbsent(claveEvento(e), k -> new ArrayList<>()).add(e.getMinuto());
        }

        for (Plan p : planes) {

            if (!p.seGuarda()) {
                continue;
            }

            PartidoLiveEvento e = p.evento();
            List<Integer> minutos = antes.get(claveEvento(e));

            if (minutos == null || minutos.isEmpty()) {

                if (!a.previos().isEmpty()) {
                    nuevos.add(descripcion(p.hecho()) + " (" + e.getMinuto() + "')");
                }

            } else {

                Integer previo = minutos.remove(0);

                if (!Objects.equals(previo, e.getMinuto())) {
                    cambiosDeMinuto.add(descripcion(p.hecho()) + ": minuto " + previo + " → " + e.getMinuto());
                }
            }
        }

        if (a.previos().isEmpty()) {
            return new Diferencias(List.of(), List.of(), List.of(), alineacionDiferente(a));
        }

        alineacion = alineacionDiferente(a);

        return new Diferencias(seAnularan, nuevos, cambiosDeMinuto, alineacion);
    }

    private List<String> alineacionDiferente(Analisis a) {

        List<AlineacionJugador> actual = alineacionDao.obtener(a.partido().getId());

        if (actual.isEmpty()) {
            return List.of();
        }

        Set<Long> titularesAntes = new LinkedHashSet<>();
        Set<Long> suplentesAntes = new LinkedHashSet<>();

        for (AlineacionJugador j : actual) {
            (j.titular() ? titularesAntes : suplentesAntes).add(j.jugadorId());
        }

        Set<Long> titularesAhora = new LinkedHashSet<>();
        Set<Long> suplentesAhora = new LinkedHashSet<>();

        for (JugadorActaVista j : a.jugadores()) {

            if (j.jugadorId() == null) {
                continue;
            }

            if (j.titular()) {
                titularesAhora.add(j.jugadorId());
            } else if (j.suplente()) {
                suplentesAhora.add(j.jugadorId());
            }
        }

        List<String> resultado = new ArrayList<>();

        for (Long id : titularesAhora) {
            if (!titularesAntes.contains(id)) {
                resultado.add("Titular nuevo: " + nombre(a.nombres(), id));
            }
        }

        for (Long id : titularesAntes) {
            if (!titularesAhora.contains(id)) {
                resultado.add("Ya no es titular: " + nombre(a.nombres(), id));
            }
        }

        for (Long id : suplentesAhora) {
            if (!suplentesAntes.contains(id)) {
                resultado.add("Suplente nuevo: " + nombre(a.nombres(), id));
            }
        }

        for (Long id : suplentesAntes) {
            if (!suplentesAhora.contains(id) && !titularesAhora.contains(id)) {
                resultado.add("Sale de la alineación: " + nombre(a.nombres(), id));
            }
        }

        return resultado;
    }

    private static String nombre(Map<Long, JugadorBasico> nombres, Long id) {

        JugadorBasico j = nombres.get(id);

        return j == null ? "jugador " + id : j.nombreCompleto();
    }

    private static String claveEvento(PartidoLiveEvento e) {

        String quien = e.isRival() ? "R" + e.getDorsalRival()
                : e.getJugadorId() != null ? String.valueOf(e.getJugadorId())
                        : PartidoLiveEvento.GOL_CONTRA.equals(e.getTipo()) ? "R" + e.getDorsalRival()
                                : "T" + e.getAutorTexto();

        return e.getTipo() + "|" + quien + "|" + e.getJugadorEntraId();
    }

    private static String descripcionEvento(PartidoLiveEvento e, Map<Long, JugadorBasico> nombres) {

        String quien = e.isRival() || PartidoLiveEvento.GOL_CONTRA.equals(e.getTipo())
                ? "rival" + (e.getDorsalRival() == null ? "" : " (" + e.getDorsalRival() + ")")
                : e.getJugadorId() != null ? nombre(nombres, e.getJugadorId())
                        : e.getAutorTexto() == null ? "?" : e.getAutorTexto();

        String entra = e.getJugadorEntraId() == null ? "" : " → entra " + nombre(nombres, e.getJugadorEntraId());

        return e.getTipo() + " · " + quien + entra + (e.getMinuto() == null ? "" : " (" + e.getMinuto() + "')")
                + (PartidoLiveEvento.ORIGEN_ACTA_FFCV.equals(e.getOrigen()) ? " [acta anterior]" : " [directo]");
    }

    // ------------------------------------------------------------------
    // Confirmar
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public ResultadoImportacionActa confirmar(String usuario, ConfirmarActaRequest request) {

        if (request == null || request.acta() == null) {
            throw new IllegalArgumentException("No hay nada que confirmar");
        }

        ActaFfcv acta = request.acta();

        validarActa(acta);

        Analisis a = analizar(acta, request.partidoId());

        if (acta.suspendido()) {
            throw new IllegalArgumentException(
                    "El partido figura como suspendido en el acta: no se importa. Marca el partido como suspendido.");
        }

        if (!a.errores().isEmpty()) {
            throw new IllegalArgumentException(String.join(". ", a.errores()));
        }

        if (a.partido() == null) {
            throw new IllegalArgumentException("Elige el partido al que corresponde el acta");
        }

        Long partidoId = a.partido().getId();
        Long equipoId = a.equipo().getId();

        // Quién es quién: todos los jugadores del acta (nuestro lado) tienen que estar decididos.
        Map<String, Long> elegidos = request.jugadores() == null ? Map.of() : request.jugadores();
        Map<Long, Long> decididos = new LinkedHashMap<>();
        List<String> sinDecidir = new ArrayList<>();

        for (JugadorActa j : a.nuestro().jugadores()) {

            String clave = String.valueOf(j.codigo());

            if (!elegidos.containsKey(clave)) {
                sinDecidir.add(j.nombre());
                continue;
            }

            Long id = elegidos.get(clave);

            if (id != null && id > 0) {
                decididos.put(j.codigo(), id);
            }
        }

        if (!sinDecidir.isEmpty()) {
            throw new IllegalArgumentException("Faltan jugadores por emparejar: " + String.join(", ", sinDecidir));
        }

        Map<Long, JugadorActa> jugadorDeId = new HashMap<>();

        for (Map.Entry<Long, Long> e : decididos.entrySet()) {

            JugadorActa jugadorActa = a.nuestro().jugadores().stream().filter(j -> j.codigo() == e.getKey())
                    .findFirst().orElseThrow();

            if (jugadorDeId.put(e.getValue(), jugadorActa) != null) {
                throw new IllegalArgumentException("Dos jugadores del acta están emparejados con el mismo jugador ("
                        + jugadorActa.nombre() + ")");
            }
        }

        Map<Long, JugadorBasico> existentes = new HashMap<>();
        eventoDao.obtenerJugadoresBasicos(decididos.values()).forEach(j -> existentes.put(j.id(), j));

        for (Long id : decididos.values()) {
            if (!existentes.containsKey(id)) {
                throw new IllegalArgumentException("El jugador " + id + " no existe");
            }
        }

        // Los códigos de la FFCV: no se pisa el de otro jugador ni se cambia el que ya tiene uno distinto.
        Map<Long, Long> codigosAsignados = actaDao.jugadoresPorCodigo(decididos.keySet());
        List<long[]> porAsignar = new ArrayList<>();

        for (Map.Entry<Long, Long> e : decididos.entrySet()) {

            long codigo = e.getKey();
            Long jugadorId = e.getValue();
            Long dueno = codigosAsignados.get(codigo);

            if (dueno != null && !dueno.equals(jugadorId)) {
                throw new IllegalArgumentException("El código de la FFCV " + codigo + " ya lo tiene "
                        + nombre(existentesOCarga(existentes, dueno), dueno) + ": no se puede asignar a "
                        + existentes.get(jugadorId).nombreCompleto());
            }

            Long codigoDelJugador = actaDao.codigoDelJugador(jugadorId);

            if (codigoDelJugador != null && codigoDelJugador != codigo) {
                throw new IllegalArgumentException(existentes.get(jugadorId).nombreCompleto()
                        + " ya tiene el código de la FFCV " + codigoDelJugador + ", distinto del del acta (" + codigo
                        + ")");
            }

            if (dueno == null) {
                porAsignar.add(new long[] { jugadorId, codigo });
            }
        }

        partidoDao.bloquearPorId(partidoId);

        LocalDateTime ahora = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        LocalDateTime inicio = acta.inicio();
        int golesFavor = a.nuestro().goles();
        int golesContra = a.rival().goles();

        // 1. Códigos de la FFCV.
        try {
            for (long[] par : porAsignar) {
                actaDao.asignarCodigoJugador(par[0], par[1]);
            }
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("Un código de la FFCV ya lo tiene otro jugador");
        }

        // 2. Partido: resultado y acta, sin avisos de resultado ni push.
        actaDao.guardarActa(partidoId, golesFavor, golesContra, golesFavor + "-" + golesContra, acta.codacta(),
                inicio);

        // Con resultado, un partido suspendido deja de estarlo
        if (suspensionService != null && a.partido().isSuspendido()) {
            suspensionService.reactivarSiProcede(a.partido(), null, null, true);
        }

        // 3. Alineación: titulares y suplentes del acta, por dorsal. La convocatoria no se toca.
        List<Long> titulares = alineados(a.nuestro(), decididos, true);
        List<Long> suplentes = alineados(a.nuestro(), decididos, false);

        alineacionDao.reemplazar(partidoId, alineacionDao.obtenerFormacion(partidoId), titulares, suplentes);

        // 4. Eventos que el acta sustituye: se anulan (no se borran: quedan en el historial).
        int anulados = 0;

        for (PartidoLiveEvento previo : eventoDao.obtenerNoAnuladosPorPartido(partidoId)) {

            if (TIPOS_SUSTITUIDOS.contains(previo.getTipo())) {
                anulados += eventoDao.anular(previo.getId(), ahora);
            }
        }

        // 5. Eventos del acta, ordenados como la cronología: FECHA = hora del partido + minuto (+1 s por evento
        // del mismo minuto, para que el orden por FECHA e ID sea el del acta).
        Set<String> estructurales = new HashSet<>();

        for (PartidoLiveEvento e : eventoDao.obtenerNoAnuladosPorPartido(partidoId)) {
            estructurales.add(e.getTipo());
        }

        int creados = 0;

        if (!estructurales.contains(PartidoLiveEvento.INICIO)) {
            creados += crearEstructural(partidoId, PartidoLiveEvento.INICIO, inicio, false);
        }

        List<Plan> planes = planificar(a, decididos);
        Map<Integer, Integer> porMinuto = new HashMap<>();
        int ultimoMinuto = 90;
        List<String> avisos = new ArrayList<>(a.avisos());

        for (Plan p : planes) {

            if (!p.seGuarda()) {
                avisos.add("No se ha guardado: " + descripcion(p.hecho()) + " (" + p.motivoNoSeGuarda() + ")");
                continue;
            }

            PartidoLiveEvento e = p.evento();
            int n = porMinuto.merge(e.getMinuto(), 1, Integer::sum) - 1;

            e.setPartidoId(partidoId);
            e.setFecha(inicio.plusMinutes(e.getMinuto()).plusSeconds(n));
            ultimoMinuto = Math.max(ultimoMinuto, e.getMinuto());
            eventoDao.crear(e);
            creados++;
        }

        if (!estructurales.contains(PartidoLiveEvento.DESCANSO)) {
            creados += crearEstructural(partidoId, PartidoLiveEvento.DESCANSO,
                    inicio.plusMinutes(45).plusSeconds(30), false);
        }

        if (!estructurales.contains(PartidoLiveEvento.SEGUNDA_PARTE)) {
            creados += crearEstructural(partidoId, PartidoLiveEvento.SEGUNDA_PARTE,
                    inicio.plusMinutes(45).plusSeconds(40), false);
        }

        // 6. Estadísticas: las mismas que calcula el directo al terminar, con los eventos no anulados. El FINAL va el
        // último para que ya existan los demás.
        int estadisticas = 0;

        List<PartidoLiveEvento> vigentes = eventoDao.obtenerNoAnuladosPorPartido(partidoId);
        boolean admiteEstadisticas = equipoGestionDao.equipoAdmiteEstadisticas(equipoId);

        if (admiteEstadisticas) {

            estadisticaDao.eliminarPorPartido(partidoId);

            for (PartidoEstadisticaJugador estadistica : EstadisticasDeEventos.calcular(partidoId, vigentes)
                    .porJugador().values()) {
                estadisticaDao.guardar(estadistica);
                estadisticas++;
            }
        }

        if (!estructurales.contains(PartidoLiveEvento.FINAL)) {
            creados += crearEstructural(partidoId, PartidoLiveEvento.FINAL,
                    inicio.plusMinutes(ultimoMinuto).plusSeconds(30), admiteEstadisticas);
        }

        // 7. Que la web y la app lo vean al momento. Ninguna notificación.
        estadisticasPublicas.vaciarCache();

        logger.info("Acta FFCV importada: usuario={}, partidoId={}, codacta={}, resultado={}-{}, eventosAnulados={}, "
                + "eventosCreados={}, alineados={}, estadisticas={}, codigosAsignados={}", usuario, partidoId,
                acta.codacta(), golesFavor, golesContra, anulados, creados, titulares.size() + suplentes.size(),
                estadisticas, porAsignar.size());

        return new ResultadoImportacionActa(partidoId, golesFavor + "-" + golesContra, anulados, creados,
                titulares.size() + suplentes.size(), estadisticas, porAsignar.size(), avisos);
    }

    private Map<Long, JugadorBasico> existentesOCarga(Map<Long, JugadorBasico> existentes, Long id) {

        if (!existentes.containsKey(id)) {
            eventoDao.obtenerJugadoresBasicos(List.of(id)).forEach(j -> existentes.put(j.id(), j));
        }

        return existentes;
    }

    private int crearEstructural(Long partidoId, String tipo, LocalDateTime fecha, boolean estadisticasGuardadas) {

        PartidoLiveEvento e = new PartidoLiveEvento();
        e.setPartidoId(partidoId);
        e.setTipo(tipo);
        e.setFecha(fecha);
        e.setUsuarioAppId(null);
        e.setOrigen(PartidoLiveEvento.ORIGEN_ACTA_FFCV);
        e.setEstadisticasGuardadas(estadisticasGuardadas);
        eventoDao.crear(e);

        return 1;
    }

    /** Los jugadores emparejados del acta que son titulares (o suplentes), por dorsal. */
    private static List<Long> alineados(LadoActa nuestro, Map<Long, Long> decididos, boolean titulares) {

        return nuestro.jugadores().stream()
                .filter(j -> titulares ? j.titular() : (j.suplente() && !j.titular()))
                .filter(j -> decididos.containsKey(j.codigo()))
                .sorted(Comparator.comparing((JugadorActa j) -> j.dorsal() == null ? 999 : j.dorsal()))
                .map(j -> decididos.get(j.codigo()))
                .distinct()
                .collect(Collectors.toList());
    }
}
