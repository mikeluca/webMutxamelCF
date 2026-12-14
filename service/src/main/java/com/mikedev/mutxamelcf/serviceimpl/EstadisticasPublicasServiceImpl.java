package com.mikedev.mutxamelcf.serviceimpl;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mikedev.mutxamelcf.dao.ClasificacionDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.EstadisticasPublicasDao;
import com.mikedev.mutxamelcf.dao.PartidoAlineacionDao;
import com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao;
import com.mikedev.mutxamelcf.dao.TemporadaDao;
import com.mikedev.mutxamelcf.model.AlineacionPartido;
import com.mikedev.mutxamelcf.model.Clasificacion;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticaPartidoJugador;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.JugadorFila;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Lideres;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Racha;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.Resumen;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO.Cabecera;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO.PorPartido;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO.Totales;
import com.mikedev.mutxamelcf.model.JugadorEstadistico;
import com.mikedev.mutxamelcf.model.JugadorFicha;
import com.mikedev.mutxamelcf.model.PartidoEstadistico;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;
import com.mikedev.mutxamelcf.model.Temporada;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;
import com.mikedev.mutxamelcf.util.ImageUtils;

/**
 * Estadísticas públicas de la temporada de un equipo y de sus jugadores, calculadas con lo que ya hay (alineaciones,
 * eventos del directo y estadísticas guardadas). Las reglas están en docs/estadisticas-publicas.md.
 *
 * <p>
 * Una consulta por bloque para todos los partidos del equipo (partidos, alineaciones, eventos, estadísticas, jugadores);
 * el resultado se guarda en memoria por equipo {@link #MINUTOS_CACHE} minutos.
 */
@Service
public class EstadisticasPublicasServiceImpl implements EstadisticasPublicasService {

    static final int MINUTOS_CACHE = 5;

    private static final int TOP = 5;
    private static final int MAYORIA_DE_EDAD = 18;
    private static final LocalDate SIN_INICIO = LocalDate.of(1900, 1, 1);

    private final EquipoDao equipoDao;
    private final EquipoGestionDao equipoGestionDao;
    private final TemporadaDao temporadaDao;
    private final EstadisticasPublicasDao estadisticasDao;
    private final PartidoLiveEventoDao eventoDao;
    private final PartidoAlineacionDao alineacionDao;
    private final ClasificacionDao clasificacionDao;
    private final Clock clock;

    /** Nombres de EQUIPO con estadísticas públicas, separados por comas. */
    @Value("${estadisticas.publicas.equipos:Primer Equipo}")
    private String nombresEquipos = "Primer Equipo";

    /** Duración de cada parte según la modalidad del equipo (retransmision.minutos-parte.*). */
    @Value("${retransmision.minutos-parte.F11:45}")
    private int minutosParteF11 = 45;

    @Value("${retransmision.minutos-parte.F8:25}")
    private int minutosParteF8 = 25;

    @Value("${retransmision.minutos-parte.F5:20}")
    private int minutosParteF5 = 20;

    private final Map<Long, Guardado> cache = new ConcurrentHashMap<>();

    public EstadisticasPublicasServiceImpl(
            EquipoDao equipoDao,
            EquipoGestionDao equipoGestionDao,
            TemporadaDao temporadaDao,
            EstadisticasPublicasDao estadisticasDao,
            PartidoLiveEventoDao eventoDao,
            PartidoAlineacionDao alineacionDao,
            ClasificacionDao clasificacionDao,
            Clock clock) {

        this.equipoDao = equipoDao;
        this.equipoGestionDao = equipoGestionDao;
        this.temporadaDao = temporadaDao;
        this.estadisticasDao = estadisticasDao;
        this.eventoDao = eventoDao;
        this.alineacionDao = alineacionDao;
        this.clasificacionDao = clasificacionDao;
        this.clock = clock;
    }

    /** El cálculo de un equipo: la respuesta del equipo y la ficha de cada jugador mayor de edad. */
    private record Calculo(EstadisticasTemporadaEquipoDTO equipo, Map<Long, EstadisticasTemporadaJugadorDTO> jugadores) {
    }

    private record Guardado(Instant calculado, Calculo calculo) {
    }

    /** Lo que se sabe de un jugador en un partido (ver {@link #jugadasDelPartido}). */
    private record Jugada(boolean titular, Boolean jugo, boolean minutosConocidos, Integer entrada, Integer salida,
            Integer minutos) {
    }

    // ------------------------------------------------------------------
    // API
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<EquipoEstadisticasPublicasDTO> equipos() {

        return equiposPublicos().stream()
                .map(e -> new EquipoEstadisticasPublicasDTO(e.getId(), e.getNombre()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EstadisticasTemporadaEquipoDTO estadisticasEquipo(Long equipoId) {

        Equipo equipo = equipoPublico(equipoId);

        return equipo == null ? null : calculo(equipo).equipo();
    }

    @Override
    @Transactional(readOnly = true)
    public EstadisticasTemporadaJugadorDTO estadisticasJugador(Long jugadorId) {

        if (jugadorId == null) {
            return null;
        }

        for (Equipo equipo : equiposPublicos()) {

            EstadisticasTemporadaJugadorDTO jugador = calculo(equipo).jugadores().get(jugadorId);

            if (jugador != null) {
                return jugador;
            }
        }

        return null;
    }

    /** Descarta lo guardado en memoria (lo usan los tests; en producción caduca solo a los 5 minutos). */
    @Override
    public void vaciarCache() {
        cache.clear();
    }

    // ------------------------------------------------------------------
    // Qué equipos
    // ------------------------------------------------------------------

    private List<Equipo> equiposPublicos() {

        List<Equipo> equipos = new ArrayList<>();
        Set<Long> vistos = new LinkedHashSet<>();

        for (String nombre : nombresEquipos == null ? new String[0] : nombresEquipos.split(",")) {

            if (nombre.isBlank()) {
                continue;
            }

            Equipo equipo = equipoDao.obtenerEquipoPorNombre(nombre.trim());

            if (equipo != null && equipo.getId() != null && vistos.add(equipo.getId())
                    && equipoGestionDao.equipoAdmiteEstadisticas(equipo.getId())) {
                equipos.add(equipo);
            }
        }

        return equipos;
    }

    private Equipo equipoPublico(Long equipoId) {

        if (equipoId == null) {
            return null;
        }

        return equiposPublicos().stream().filter(e -> equipoId.equals(e.getId())).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------
    // Cálculo (con caché)
    // ------------------------------------------------------------------

    private Calculo calculo(Equipo equipo) {

        Instant ahora = clock.instant();
        Guardado guardado = cache.get(equipo.getId());

        if (guardado != null && guardado.calculado().plusSeconds(MINUTOS_CACHE * 60L).isAfter(ahora)) {
            return guardado.calculo();
        }

        Calculo nuevo = calcular(equipo);
        cache.put(equipo.getId(), new Guardado(ahora, nuevo));

        return nuevo;
    }

    private Calculo calcular(Equipo equipo) {

        LocalDate hoy = LocalDate.now(clock);
        Temporada temporada = temporadaDao.obtenerTemporadaActiva();

        LocalDate desde = temporada == null ? LocalDate.of(2100, 1, 1)
                : temporada.getFechaInicio() == null ? SIN_INICIO : aLocalDate(temporada.getFechaInicio());
        LocalDate hasta = temporada == null ? SIN_INICIO
                : temporada.getFechaFin() == null ? hoy.plusYears(1) : aLocalDate(temporada.getFechaFin());

        // Un partido de 90 minutos en F11: dos partes de retransmision.minutos-parte.F11.
        int duracion = 2 * RelojDirecto.minutosParte(equipo.getModalidad(), minutosParteF11, minutosParteF8,
                minutosParteF5);

        List<PartidoEstadistico> partidos = estadisticasDao.partidos(equipo.getId(), desde, hasta);
        List<Long> partidoIds = partidos.stream().map(PartidoEstadistico::id).toList();

        Map<Long, List<AlineacionPartido>> alineaciones = new HashMap<>();
        estadisticasDao.alineaciones(partidoIds)
                .forEach(a -> alineaciones.computeIfAbsent(a.partidoId(), k -> new ArrayList<>()).add(a));

        Map<Long, List<PartidoLiveEvento>> eventos = new HashMap<>();
        eventoDao.obtenerNoAnuladosDePartidos(partidoIds)
                .forEach(e -> eventos.computeIfAbsent(e.getPartidoId(), k -> new ArrayList<>()).add(e));

        Map<String, EstadisticaPartidoJugador> estadisticas = new HashMap<>();
        estadisticasDao.estadisticas(partidoIds)
                .forEach(e -> estadisticas.put(e.partidoId() + ":" + e.jugadorId(), e));

        // Qué pasó con cada jugador en cada partido, y si los minutos de todos los partidos son fiables.
        Map<Long, Map<Long, Jugada>> jugadas = new HashMap<>();
        boolean minutosCompletos = true;

        for (PartidoEstadistico partido : partidos) {

            List<AlineacionPartido> alineacion = alineaciones.getOrDefault(partido.id(), List.of());

            if (alineacion.isEmpty()) {
                continue;
            }

            Map<Long, Jugada> delPartido = jugadasDelPartido(alineacion, eventos.getOrDefault(partido.id(), List.of()),
                    duracion);

            jugadas.put(partido.id(), delPartido);

            if (delPartido.values().stream().anyMatch(j -> !j.minutosConocidos())) {
                minutosCompletos = false;
            }
        }

        Set<Long> jugadorIds = new LinkedHashSet<>();
        alineaciones.values().forEach(lista -> lista.forEach(a -> jugadorIds.add(a.jugadorId())));

        long temporadaId = temporada == null || temporada.getId() == null ? -1 : temporada.getId();

        Map<Long, JugadorEstadistico> datos = new HashMap<>();
        estadisticasDao.jugadores(jugadorIds, temporadaId).forEach(j -> datos.put(j.id(), j));

        // Nombre de retransmisión y foto: la regla de la ficha pública del partido (foto solo de mayores de edad).
        Map<Long, JugadorFicha> fichas = new HashMap<>();
        if (!jugadorIds.isEmpty()) {
            alineacionDao.obtenerJugadoresFicha(jugadorIds, hoy.getYear() - MAYORIA_DE_EDAD, equipo.getId())
                    .forEach(f -> fichas.put(f.jugador().id(), f));
        }

        List<JugadorFila> tabla = new ArrayList<>();
        Map<Long, EstadisticasTemporadaJugadorDTO> fichasJugadores = new HashMap<>();

        for (Long jugadorId : jugadorIds) {

            JugadorFicha ficha = fichas.get(jugadorId);

            if (ficha == null) {
                continue;
            }

            JugadorEstadistico dato = datos.get(jugadorId);
            boolean menor = esMenor(dato, hoy, equipo.getId());
            boolean invitado = dato == null || !equipo.getId().equals(dato.equipoId());
            String nombre = ficha.jugador().nombreEnDirecto();
            String nombreCompleto = ficha.jugador().nombreCompleto().replaceAll("\\s+", " ").trim();
            Integer dorsal = dato != null ? dato.dorsal() : ficha.jugador().dorsal();
            String posicion = dato == null ? null : dato.posicion();
            String foto = menor ? null : ImageUtils.convertirAMiniaturaBase64(ficha.foto());

            List<PorPartido> porPartido = new ArrayList<>();
            int convocatorias = 0;
            int titular = 0;
            int jugados = 0;
            int minutos = 0;
            int goles = 0;
            int amarillas = 0;
            int rojas = 0;
            boolean completos = true;

            for (PartidoEstadistico partido : partidos) {

                Jugada jugada = jugadas.getOrDefault(partido.id(), Map.of()).get(jugadorId);
                EstadisticaPartidoJugador est = estadisticas.get(partido.id() + ":" + jugadorId);

                int golesPartido = est == null ? 0 : est.goles();
                int amarillasPartido = est == null ? 0 : est.amarillas();
                int rojasPartido = est == null ? 0 : est.rojas();

                goles += golesPartido;
                amarillas += amarillasPartido;
                rojas += rojasPartido;

                boolean convocado = jugada != null;

                if (convocado) {
                    convocatorias++;

                    if (jugada.titular()) {
                        titular++;
                    }

                    if (Boolean.TRUE.equals(jugada.jugo())) {
                        jugados++;
                    }

                    if (jugada.minutos() != null) {
                        minutos += jugada.minutos();
                    }

                    if (!jugada.minutosConocidos()) {
                        completos = false;
                    }
                }

                porPartido.add(new PorPartido(partido.id(), partido.jornada(), partido.dia(), partido.rival(),
                        partido.local(), resultado(partido), convocado, convocado && jugada.titular(),
                        convocado ? jugada.jugo() : Boolean.FALSE,
                        !convocado || jugada.minutosConocidos(),
                        convocado ? jugada.entrada() : null,
                        convocado ? jugada.salida() : null,
                        convocado ? jugada.minutos() : Integer.valueOf(0),
                        golesPartido, amarillasPartido, rojasPartido > 0));
            }

            tabla.add(new JugadorFila(jugadorId, nombre, dorsal, posicion, foto, menor, invitado, convocatorias,
                    titular, convocatorias - titular, jugados, minutos, goles, amarillas, rojas));

            // Un menor sale en la tabla del equipo (con su nombre, como en la ficha del partido) pero no tiene ficha.
            if (!menor) {
                fichasJugadores.put(jugadorId, new EstadisticasTemporadaJugadorDTO(
                        new Cabecera(jugadorId, nombre, nombreCompleto, dorsal, posicion, equipo.getId(),
                                equipo.getNombre(), foto, invitado),
                        new Totales(convocatorias, titular, convocatorias - titular, jugados, minutos, goles,
                                amarillas, rojas, completos),
                        List.copyOf(porPartido)));
            }
        }

        tabla.sort(Comparator
                .comparing(JugadorFila::dorsal, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(JugadorFila::nombre, String.CASE_INSENSITIVE_ORDER));

        EstadisticasTemporadaEquipoDTO dto = new EstadisticasTemporadaEquipoDTO(
                resumen(partidos, equipo.getId(), temporada),
                partidos.stream().map(EstadisticasPublicasServiceImpl::racha).toList(),
                lideres(tabla, minutosCompletos),
                List.copyOf(tabla),
                minutosCompletos);

        return new Calculo(dto, fichasJugadores);
    }

    // ------------------------------------------------------------------
    // Minutos de un partido
    // ------------------------------------------------------------------

    /**
     * Qué hizo cada jugador de la alineación del partido. Solo cuentan los eventos no anulados y nuestros (RIVAL = 0), y
     * ningún minuto pasa de {@code duracion} (un añadido cuenta como el final).
     *
     * <ul>
     * <li>Entrada: 0 si es titular; si es suplente, el minuto del CAMBIO en que entra (si no entra, no jugó).</li>
     * <li>Salida: el menor entre la duración, el CAMBIO en que sale, su TARJETA_ROJA y su segunda TARJETA_AMARILLA.</li>
     * <li>Minutos: max(0, salida - entrada).</li>
     * </ul>
     *
     * Sin eventos de directo en el partido, o con algún CAMBIO, TARJETA_ROJA o segunda amarilla sin minuto, no se puede
     * saber: todos quedan como convocados (titular o suplente) con {@code jugo} y los minutos a null.
     */
    private static Map<Long, Jugada> jugadasDelPartido(List<AlineacionPartido> alineacion,
            List<PartidoLiveEvento> eventos, int duracion) {

        Map<Long, Jugada> jugadas = new LinkedHashMap<>();

        List<PartidoLiveEvento> nuestros = eventos.stream().filter(e -> !e.isRival()).toList();

        boolean desconocido = eventos.isEmpty();

        Map<Long, Integer> entradas = new HashMap<>();
        Map<Long, Integer> salidas = new HashMap<>();

        Set<Long> dobles = TarjetasEventos.dobles(nuestros);

        for (PartidoLiveEvento evento : nuestros) {

            boolean cambio = PartidoLiveEvento.CAMBIO.equals(evento.getTipo());
            boolean expulsion = PartidoLiveEvento.TARJETA_ROJA.equals(evento.getTipo())
                    || dobles.contains(evento.getId());

            if (!cambio && !expulsion) {
                continue;
            }

            if (evento.getMinuto() == null) {
                desconocido = true;
                continue;
            }

            int minuto = Math.max(0, Math.min(evento.getMinuto(), duracion));

            if (evento.getJugadorId() != null) {
                salidas.merge(evento.getJugadorId(), minuto, Math::min);
            }

            if (cambio && evento.getJugadorEntraId() != null) {
                entradas.merge(evento.getJugadorEntraId(), minuto, Math::min);
            }
        }

        for (AlineacionPartido fila : alineacion) {

            if (desconocido) {
                jugadas.put(fila.jugadorId(), new Jugada(fila.titular(), null, false, null, null, null));
                continue;
            }

            Integer entrada = fila.titular() ? Integer.valueOf(0) : entradas.get(fila.jugadorId());

            if (entrada == null) {
                jugadas.put(fila.jugadorId(), new Jugada(false, false, true, null, null, 0));
                continue;
            }

            int salida = Math.min(duracion, salidas.getOrDefault(fila.jugadorId(), duracion));

            jugadas.put(fila.jugadorId(), new Jugada(fila.titular(), true, true, entrada, salida,
                    Math.max(0, salida - entrada)));
        }

        return jugadas;
    }

    // ------------------------------------------------------------------
    // Resumen, racha y líderes
    // ------------------------------------------------------------------

    private Resumen resumen(List<PartidoEstadistico> partidos, Long equipoId, Temporada temporada) {

        int ganados = 0;
        int empatados = 0;
        int perdidos = 0;
        int golesFavor = 0;
        int golesContra = 0;

        for (PartidoEstadistico partido : partidos) {

            golesFavor += partido.golesFavor();
            golesContra += partido.golesContra();

            switch (letra(partido)) {
                case "G" -> ganados++;
                case "E" -> empatados++;
                default -> perdidos++;
            }
        }

        Clasificacion fila = temporada == null || temporada.getId() == null ? null
                : filaDeLiga(clasificacionDao.obtenerPorEquipoYTemporada(equipoId, temporada.getId()));

        return new Resumen(partidos.size(), ganados, empatados, perdidos, golesFavor, golesContra,
                fila == null ? null : fila.getPosicion(), fila == null ? null : fila.getPuntos());
    }

    /**
     * Nuestra fila de la clasificación de la liga: de las competiciones del equipo se descartan las de copa (su nombre
     * empieza por "Copa", como las guarda el importador de Veteranos) y se toma la de más equipos.
     */
    private static Clasificacion filaDeLiga(List<Clasificacion> filas) {

        Map<String, List<Clasificacion>> porCompeticion = new LinkedHashMap<>();

        for (Clasificacion fila : filas) {

            String competicion = String.valueOf(fila.getCompeticion());

            if (!esCopa(competicion)) {
                porCompeticion.computeIfAbsent(competicion, k -> new ArrayList<>()).add(fila);
            }
        }

        return porCompeticion.values().stream()
                .max(Comparator.comparingInt(List::size))
                .flatMap(grupo -> grupo.stream().filter(Clasificacion::isEsNuestro).findFirst())
                .orElse(null);
    }

    private static boolean esCopa(String competicion) {

        String normalizado = Normalizer.normalize(competicion, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();

        return normalizado.startsWith("copa");
    }

    private static String letra(PartidoEstadistico partido) {

        if (partido.golesFavor() > partido.golesContra()) {
            return "G";
        }

        return partido.golesFavor() == partido.golesContra() ? "E" : "P";
    }

    private static String resultado(PartidoEstadistico partido) {
        return partido.golesFavor() + "-" + partido.golesContra();
    }

    private static Racha racha(PartidoEstadistico partido) {

        return new Racha(partido.id(), partido.jornada(), partido.rival(), resultado(partido), partido.golesFavor(),
                partido.golesContra(), partido.local(), letra(partido), partido.tipo());
    }

    private static Lideres lideres(List<JugadorFila> tabla, boolean minutosCompletos) {

        Comparator<JugadorFila> porNombre = Comparator.comparing(JugadorFila::nombre, String.CASE_INSENSITIVE_ORDER);

        List<JugadorFila> goles = tabla.stream()
                .filter(j -> j.goles() > 0)
                .sorted(Comparator.comparingInt(JugadorFila::goles).reversed().thenComparing(porNombre))
                .limit(TOP)
                .toList();

        List<JugadorFila> minutos = !minutosCompletos ? List.of()
                : tabla.stream()
                        .filter(j -> j.minutos() > 0)
                        .sorted(Comparator.comparingInt(JugadorFila::minutos).reversed().thenComparing(porNombre))
                        .limit(TOP)
                        .toList();

        List<JugadorFila> tarjetas = tabla.stream()
                .filter(j -> j.rojas() > 0 || j.amarillas() > 0)
                .sorted(Comparator.comparingInt(JugadorFila::rojas).reversed()
                        .thenComparing(Comparator.comparingInt(JugadorFila::amarillas).reversed())
                        .thenComparing(porNombre))
                .limit(TOP)
                .toList();

        return new Lideres(goles, minutos, tarjetas);
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    /**
     * Menor de edad hoy: nacido después de (año actual - 18). Sin año de nacimiento, la misma regla que la foto de la
     * ficha del partido: es mayor si es del propio equipo; si no (un invitado sin año), se trata como menor.
     */
    private static boolean esMenor(JugadorEstadistico dato, LocalDate hoy, Long equipoId) {

        if (dato == null) {
            return true;
        }

        if (dato.anioNacimiento() != null) {
            return dato.anioNacimiento() > hoy.getYear() - MAYORIA_DE_EDAD;
        }

        return !equipoId.equals(dato.equipoId());
    }

    private static LocalDate aLocalDate(Date fecha) {

        if (fecha instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }

        return fecha.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
