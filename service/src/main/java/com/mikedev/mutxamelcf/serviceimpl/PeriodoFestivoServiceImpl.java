package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.CategoriaEdadDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.model.CategoriaEdad;
import com.mikedev.mutxamelcf.model.FestivoEnRango;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.ResumenFestivo;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@Service
public class PeriodoFestivoServiceImpl implements PeriodoFestivoService {

    private static final Logger logger = LoggerFactory.getLogger(PeriodoFestivoServiceImpl.class);

    static final int MAXIMO_DIAS = 90;

    /** Si alguna sesión quitada era en los próximos días, se avisa a los equipos afectados. */
    static final int DIAS_DE_AVISO = 7;

    /** 403 a quien no es ADMIN_APP (los coordinadores ya no gestionan los festivos desde la app). */
    static final String SOLO_ADMIN_APP = "Los festivos los gestiona ahora el administrador de la app.";

    static final String MENSAJE_TEMAS_EN_ADMINISTRACION =
            "Los temas se gestionan ahora en Administración → Temas. Actualiza la app.";

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");

    private final PeriodoFestivoDao periodoFestivoDao;
    private final CategoriaEdadDao categoriaEdadDao;
    private final TemporadaService temporadaService;
    private final SesionEntrenamientoService sesionEntrenamientoService;
    private final EquipoGestionDao equipoGestionDao;
    private final ComunicacionService comunicacionService;
    private final TextosAvisos textos;
    private final IdiomasUsuarios idiomas;
    private final Clock clock;

    public PeriodoFestivoServiceImpl(PeriodoFestivoDao periodoFestivoDao, CategoriaEdadDao categoriaEdadDao,
            TemporadaService temporadaService, SesionEntrenamientoService sesionEntrenamientoService,
            EquipoGestionDao equipoGestionDao, ComunicacionService comunicacionService, TextosAvisos textos,
            IdiomasUsuarios idiomas, Clock clock) {
        this.periodoFestivoDao = periodoFestivoDao;
        this.categoriaEdadDao = categoriaEdadDao;
        this.temporadaService = temporadaService;
        this.sesionEntrenamientoService = sesionEntrenamientoService;
        this.equipoGestionDao = equipoGestionDao;
        this.comunicacionService = comunicacionService;
        this.textos = textos;
        this.idiomas = idiomas;
        this.clock = clock;
    }

    // ---- Consultas -------------------------------------------------------------------------------------------------

    @Override
    public List<PeriodoFestivoResponse> listar(Long temporadaId) {

        TemporadaDTO temporada = resolverTemporada(temporadaId);

        return periodoFestivoDao.obtenerPorTemporada(temporada.getId()).stream()
                .map(PeriodoFestivoResponse::de).toList();
    }

    @Override
    public PeriodoFestivoResponse obtener(Long id) {
        return PeriodoFestivoResponse.de(existente(id));
    }

    @Override
    public boolean puedeGestionar(Long usuarioAppId) {
        return usuarioAppId != null && usuarioAppId > 0 && equipoGestionDao.esAdminApp(usuarioAppId);
    }

    @Override
    public List<String> categorias() {
        return categoriaEdadDao.obtenerTodas().stream().map(CategoriaEdad::getCategoria).toList();
    }

    @Override
    public List<FestivoEnRango> festivosDeEquipo(Long equipoId, LocalDate desde, LocalDate hasta) {

        if (equipoId == null || desde == null || hasta == null) {
            return List.of();
        }

        return periodoFestivoDao.obtenerQueAfectanAEquipo(equipoId, desde, hasta).stream()
                .map(p -> new FestivoEnRango(p.getNombre(), p.getFechaInicio(), p.getFechaFin())).toList();
    }

    @Override
    public String nombreFestivo(Long equipoId, LocalDate fecha) {

        if (equipoId == null || fecha == null) {
            return null;
        }

        return periodoFestivoDao.obtenerQueAfectanAEquipo(equipoId, fecha, fecha).stream().findFirst()
                .map(PeriodoFestivo::getNombre).orElse(null);
    }

    @Override
    public List<PeriodoFestivoResponse> proponerDeTemporadaAnterior(Long temporadaId) {

        TemporadaDTO destino = resolverTemporada(temporadaId);
        LocalDate inicioDestino = aFecha(destino.getFechaInicio());

        // La anterior: la de mayor fecha de inicio entre las que empiezan antes que la elegida
        TemporadaDTO anterior = temporadaService.obtenerTodos().stream()
                .filter(t -> t.getId() != null && !t.getId().equals(destino.getId()) && t.getFechaInicio() != null
                        && (inicioDestino == null || aFecha(t.getFechaInicio()).isBefore(inicioDestino)))
                .max(Comparator.comparing(t -> aFecha(t.getFechaInicio()))).orElse(null);

        if (anterior == null) {
            return List.of();
        }

        List<PeriodoFestivoResponse> propuesta = new ArrayList<>();

        for (PeriodoFestivo p : periodoFestivoDao.obtenerPorTemporada(anterior.getId())) {

            // Un año después; la Semana Santa cambia de fecha cada año, así que son solo una propuesta para revisar
            LocalDate inicio = p.getFechaInicio().plusYears(1);
            LocalDate fin = p.getFechaFin().plusYears(1);

            propuesta.add(new PeriodoFestivoResponse(null, destino.getId(), p.getNombre(), inicio, fin,
                    fin.toEpochDay() - inicio.toEpochDay() + 1, p.isTodoElClub(), List.copyOf(p.getCategorias())));
        }

        return propuesta;
    }

    // ---- Crear, editar, borrar -------------------------------------------------------------------------------------

    @Override
    @Transactional
    public PeriodoFestivoOperacionResponse crear(Long usuarioAppId, String usuarioPanel, PeriodoFestivoRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        PeriodoFestivo periodo = validar(request, null);

        periodo.setCreadoPorUsuarioAppId(usuarioAppId);
        periodo.setCreadoPorPanel(usuarioAppId == null ? usuarioPanel : null);

        periodo = periodoFestivoDao.crear(periodo);

        ResumenFestivo resumen = alEntrar(periodo);

        return new PeriodoFestivoOperacionResponse(PeriodoFestivoResponse.de(periodo), resumen);
    }

    @Override
    @Transactional
    public PeriodoFestivoOperacionResponse actualizar(Long usuarioAppId, String usuarioPanel, Long id,
            PeriodoFestivoRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        PeriodoFestivo antes = existente(id);

        // La temporada no se cambia al editar
        request.setTemporadaId(antes.getTemporadaId());

        PeriodoFestivo despues = validar(request, antes);

        List<Long> equiposAntes = equiposAfectados(antes);

        despues.setId(antes.getId());
        despues.setCreadoPorUsuarioAppId(antes.getCreadoPorUsuarioAppId());
        despues.setCreadoPorPanel(antes.getCreadoPorPanel());

        periodoFestivoDao.actualizar(despues);

        // Las fechas que entran, como al crear; las que salen, como al borrar (lo que sigue siendo festivo se salta solo)
        ResumenFestivo resumen = alEntrar(despues)
                .mas(alSalir(antes, equiposAntes));

        return new PeriodoFestivoOperacionResponse(PeriodoFestivoResponse.de(despues), resumen);
    }

    @Override
    @Transactional
    public PeriodoFestivoOperacionResponse eliminar(Long usuarioAppId, String usuarioPanel, Long id) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        PeriodoFestivo periodo = existente(id);
        List<Long> equipos = equiposAfectados(periodo);

        periodoFestivoDao.eliminar(id);

        return new PeriodoFestivoOperacionResponse(null, alSalir(periodo, equipos));
    }

    /** Quita los entrenamientos de las fechas del periodo y prepara el aviso, que sale cuando se confirma la transacción. */
    private ResumenFestivo alEntrar(PeriodoFestivo periodo) {

        SesionesQuitadasPorFestivo quitadas = sesionEntrenamientoService.quitarPorFestivo(equiposAfectados(periodo),
                periodo.getFechaInicio(), periodo.getFechaFin(), periodo.getNombre());

        LocalDate hoy = LocalDate.now(clock);
        LocalDate limite = hoy.plusDays(DIAS_DE_AVISO);

        // Un solo aviso por equipo, y solo si alguna de sus sesiones quitadas era en los próximos 7 días
        List<Long> aAvisar = new ArrayList<>();

        for (Map.Entry<Long, List<LocalDate>> equipo : quitadas.fechasPorEquipo().entrySet()) {
            if (equipo.getValue().stream().anyMatch(f -> !f.isBefore(hoy) && !f.isAfter(limite))) {
                aAvisar.add(equipo.getKey());
            }
        }

        if (!aAvisar.isEmpty()) {
            despuesDelCommit(() -> avisar(aAvisar, periodo));
        }

        return new ResumenFestivo(quitadas.borradas(), quitadas.canceladas(), aAvisar.size(), 0);
    }

    /** Vuelve a generar lo que faltaba en las fechas que dejan de ser festivas (las que siguen siéndolo, se saltan). */
    private ResumenFestivo alSalir(PeriodoFestivo periodo, List<Long> equipos) {

        int regeneradas = sesionEntrenamientoService.rellenarHuecos(equipos, periodo.getFechaInicio(),
                periodo.getFechaFin());

        return new ResumenFestivo(0, 0, 0, regeneradas);
    }

    // ---- Avisos ----------------------------------------------------------------------------------------------------

    private void despuesDelCommit(Runnable accion) {

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });

        } else {

            accion.run();
        }
    }

    /** Una comunicación por equipo (y por idioma, con el texto de cada usuario) a sus jugadores y familias. La firma el club
     * (sin autor), lo haya creado quien lo haya creado y tanto desde la app como desde el panel. */
    private void avisar(List<Long> equipoIds, PeriodoFestivo periodo) {

        try {

            for (Long equipoId : equipoIds) {

                Set<Long> destinatarios = new LinkedHashSet<>();

                for (Long jugadorId : equipoGestionDao.obtenerJugadoresPorEquipo(equipoId)) {
                    destinatarios.addAll(equipoGestionDao.obtenerUsuariosPorJugador(jugadorId));
                    destinatarios.addAll(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(jugadorId));
                }

                if (destinatarios.isEmpty()) {
                    continue;
                }

                String equipo = equipoGestionDao.obtenerNombreEquipo(equipoId);
                boolean unDia = periodo.getFechaInicio().equals(periodo.getFechaFin());

                idiomas.crearPrivadaDelClubPorIdioma(comunicacionService, destinatarios, null, idioma -> {

                    String texto = unDia
                            ? textos.texto(idioma, "festivo.textoUnDia", "equipo", equipo, "fecha",
                                    periodo.getFechaInicio().format(DIA_MES), "nombre", periodo.getNombre())
                            : textos.texto(idioma, "festivo.texto", "equipo", equipo, "desde",
                                    periodo.getFechaInicio().format(DIA_MES), "hasta",
                                    periodo.getFechaFin().format(DIA_MES), "nombre", periodo.getNombre());

                    return new TextoAviso(textos.texto(idioma, "festivo.titulo"), texto);
                });
            }

        } catch (RuntimeException e) {
            // Ya está confirmado: un fallo al avisar no deshace el festivo
            logger.error("No se han podido enviar los avisos del festivo '{}'", periodo.getNombre(), e);
        }
    }

    // ---- Validación y utilidades -----------------------------------------------------------------------------------

    private void exigirPermiso(Long usuarioAppId, String usuarioPanel) {

        // El panel ya pasó la seguridad web; la app, solo ADMIN_APP (esAdminApp: no se toca esCoordinadorOAdmin)
        if (usuarioAppId == null) {

            if (usuarioPanel == null || usuarioPanel.isBlank()) {
                throw new SecurityException("Usuario no válido");
            }

            return;
        }

        if (usuarioAppId <= 0 || !equipoGestionDao.esAdminApp(usuarioAppId)) {
            throw new SecurityException(SOLO_ADMIN_APP);
        }
    }

    private PeriodoFestivo existente(Long id) {

        PeriodoFestivo periodo = id == null ? null : periodoFestivoDao.obtenerPorId(id);

        if (periodo == null) {
            throw new IllegalArgumentException("El periodo festivo no existe");
        }

        return periodo;
    }

    private TemporadaDTO resolverTemporada(Long temporadaId) {

        TemporadaDTO temporada = temporadaId == null ? temporadaService.obtenerTemporadaActiva()
                : temporadaService.obtenerPorId(temporadaId);

        if (temporada == null) {
            throw new IllegalArgumentException(
                    temporadaId == null ? "No hay ninguna temporada activa" : "La temporada no existe");
        }

        return temporada;
    }

    private PeriodoFestivo validar(PeriodoFestivoRequest request, PeriodoFestivo existente) {

        if (request == null) {
            throw new IllegalArgumentException("La petición no puede ser nula");
        }

        String nombre = request.getNombre() == null ? "" : request.getNombre().trim();

        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("El nombre es obligatorio");
        }

        if (nombre.length() > 100) {
            throw new IllegalArgumentException("El nombre no puede tener más de 100 caracteres");
        }

        if (request.getFechaInicio() == null || request.getFechaFin() == null) {
            throw new IllegalArgumentException("Las fechas de inicio y de fin son obligatorias");
        }

        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la de inicio");
        }

        long dias = request.getFechaFin().toEpochDay() - request.getFechaInicio().toEpochDay() + 1;

        if (dias > MAXIMO_DIAS) {
            throw new IllegalArgumentException("Un periodo festivo no puede durar más de " + MAXIMO_DIAS + " días");
        }

        TemporadaDTO temporada = resolverTemporada(existente != null ? existente.getTemporadaId() : request.getTemporadaId());

        LocalDate inicioTemporada = aFecha(temporada.getFechaInicio());
        LocalDate finTemporada = aFecha(temporada.getFechaFin());

        if ((inicioTemporada != null && request.getFechaInicio().isBefore(inicioTemporada))
                || (finTemporada != null && request.getFechaFin().isAfter(finTemporada))) {
            throw new IllegalArgumentException("El periodo tiene que estar dentro de la temporada ("
                    + (inicioTemporada == null ? "?" : inicioTemporada.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                    + " - "
                    + (finTemporada == null ? "?" : finTemporada.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                    + ")");
        }

        boolean todoElClub = request.getTodoElClub() == null || request.getTodoElClub();

        List<String> categorias = new ArrayList<>();

        if (!todoElClub) {

            Set<String> existentes = new LinkedHashSet<>(categorias());

            for (String categoria : request.getCategorias()) {

                String limpia = categoria == null ? "" : categoria.trim();

                if (!existentes.contains(limpia)) {
                    throw new IllegalArgumentException("La categoría '" + limpia + "' no existe");
                }

                if (!categorias.contains(limpia)) {
                    categorias.add(limpia);
                }
            }

            if (categorias.isEmpty()) {
                throw new IllegalArgumentException("Elige al menos una categoría o marca \"Todo el club\"");
            }
        }

        // Los temas ya no son de los festivos: la app 1.0.19 que los mande con valor recibe un 400 (no se ignoran en silencio)
        if (Boolean.TRUE.equals(request.getSoloTema())
                || (request.getTemaArranque() != null && !request.getTemaArranque().isBlank())) {
            throw new IllegalArgumentException(MENSAJE_TEMAS_EN_ADMINISTRACION);
        }

        PeriodoFestivo periodo = new PeriodoFestivo();

        periodo.setTemporadaId(temporada.getId());
        periodo.setNombre(nombre);
        periodo.setFechaInicio(request.getFechaInicio());
        periodo.setFechaFin(request.getFechaFin());
        periodo.setTodoElClub(todoElClub);
        periodo.setCategorias(categorias);

        return periodo;
    }

    private List<Long> equiposAfectados(PeriodoFestivo periodo) {
        return periodoFestivoDao.obtenerEquiposAfectados(periodo.isTodoElClub(), periodo.getCategorias());
    }

    private static LocalDate aFecha(java.util.Date fecha) {
        return fecha == null ? null : new java.sql.Date(fecha.getTime()).toLocalDate();
    }
}
