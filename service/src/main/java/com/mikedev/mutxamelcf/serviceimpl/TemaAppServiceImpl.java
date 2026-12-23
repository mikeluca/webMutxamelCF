package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.TemaAppDao;
import com.mikedev.mutxamelcf.model.TemaApp;
import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.model.TemasAppResponse;
import com.mikedev.mutxamelcf.service.TemaAppService;

@Service
public class TemaAppServiceImpl implements TemaAppService {

    private static final Logger logger = LoggerFactory.getLogger(TemaAppServiceImpl.class);

    static final int MAXIMO_DIAS = 120;

    /** Cuánto vive como mucho el tema de hoy en la caché (y nunca pasa de medianoche). */
    static final int CACHE_TEMA_MINUTOS = 5;

    static final String SOLO_ADMIN = "Solo el administrador de la app puede gestionar los temas";

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    /** Gana el de inicio más reciente y, a igualdad, el de mayor ID. */
    private static final Comparator<TemaApp> MANDA_PRIMERO = Comparator.comparing(TemaApp::getFechaInicio).reversed()
            .thenComparing(Comparator.comparing(TemaApp::getId).reversed());

    private final TemaAppDao temaAppDao;
    private final EquipoGestionDao equipoGestionDao;
    private final Clock clock;

    private final Object cerrojo = new Object();
    private TemaArranqueActivo enCache;
    private LocalDate diaDeLaCache;
    private Instant cacheCaduca = Instant.MIN;

    public TemaAppServiceImpl(TemaAppDao temaAppDao, EquipoGestionDao equipoGestionDao, Clock clock) {
        this.temaAppDao = temaAppDao;
        this.equipoGestionDao = equipoGestionDao;
        this.clock = clock;
    }

    // ---- Consultas ---------------------------------------------------------------------------------------------------

    @Override
    public TemasAppResponse listar() {

        LocalDate hoy = LocalDate.now(clock.withZone(MADRID));
        List<TemaApp> todos = temaAppDao.obtenerTodos().stream().filter(t -> t.getTema() != null).toList();
        TemaApp ganaHoy = ganador(todos, hoy);

        List<TemaAppResponse> temas = todos.stream().map(t -> respuesta(t, todos, hoy, ganaHoy)).toList();

        return new TemasAppResponse(temas, ganaHoy == null ? null : activo(ganaHoy));
    }

    @Override
    public TemaAppResponse obtener(Long id) {

        LocalDate hoy = LocalDate.now(clock.withZone(MADRID));
        List<TemaApp> todos = temaAppDao.obtenerTodos().stream().filter(t -> t.getTema() != null).toList();
        TemaApp tema = existente(id);

        return respuesta(tema, todos, hoy, ganador(todos, hoy));
    }

    @Override
    public boolean puedeGestionar(Long usuarioAppId) {
        return usuarioAppId != null && usuarioAppId > 0 && equipoGestionDao.esAdminApp(usuarioAppId);
    }

    @Override
    public TemaArranqueActivo temaActivo(LocalDate fecha) {

        if (fecha == null) {
            return null;
        }

        // Un tema retirado se lee como null (el DAO avisa en el log): se salta y manda el siguiente
        return temaAppDao.obtenerActivos(fecha).stream().filter(t -> t.getTema() != null).findFirst()
                .map(TemaAppServiceImpl::activo).orElse(null);
    }

    @Override
    public TemaArranqueActivo temaActivoHoy() {

        Instant ahora = clock.instant();
        LocalDate hoy = LocalDate.now(clock.withZone(MADRID));

        synchronized (cerrojo) {

            if (diaDeLaCache == null || !diaDeLaCache.equals(hoy) || !ahora.isBefore(cacheCaduca)) {

                enCache = temaActivo(hoy);
                diaDeLaCache = hoy;
                cacheCaduca = ahora.plusSeconds(CACHE_TEMA_MINUTOS * 60L);
            }

            return enCache;
        }
    }

    /** Vacía la caché: ya, y otra vez al confirmar la transacción (por si alguien la rellenó mientras tanto). */
    private void invalidar() {

        vaciarCache();

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    vaciarCache();
                }
            });
        }
    }

    private void vaciarCache() {
        synchronized (cerrojo) {
            diaDeLaCache = null;
            enCache = null;
            cacheCaduca = Instant.MIN;
        }
    }

    // ---- Crear, editar, borrar -------------------------------------------------------------------------------------

    @Override
    @Transactional
    public TemaAppResponse crear(Long usuarioAppId, String usuarioPanel, TemaAppRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        TemaApp tema = validar(request);

        tema.setCreadoPorUsuarioAppId(usuarioAppId);
        tema.setCreadoPorPanel(usuarioAppId == null ? usuarioPanel : null);

        temaAppDao.crear(tema);
        invalidar();

        logger.info("Tema de la app creado: id={}, tema={}, {} - {}", tema.getId(), tema.getTema(), tema.getFechaInicio(),
                tema.getFechaFin());

        return obtener(tema.getId());
    }

    @Override
    @Transactional
    public TemaAppResponse actualizar(Long usuarioAppId, String usuarioPanel, Long id, TemaAppRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        TemaApp antes = existente(id);
        TemaApp despues = validar(request);

        despues.setId(antes.getId());
        despues.setCreadoPorUsuarioAppId(antes.getCreadoPorUsuarioAppId());
        despues.setCreadoPorPanel(antes.getCreadoPorPanel());

        temaAppDao.actualizar(despues);
        invalidar();

        return obtener(id);
    }

    @Override
    @Transactional
    public void eliminar(Long usuarioAppId, String usuarioPanel, Long id) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        existente(id);

        temaAppDao.eliminar(id);
        invalidar();

        logger.info("Tema de la app borrado: id={}", id);
    }

    // ---- Utilidades -------------------------------------------------------------------------------------------------

    private void exigirPermiso(Long usuarioAppId, String usuarioPanel) {

        // El panel ya pasó la seguridad web; la app, solo ADMIN_APP
        if (usuarioAppId == null) {

            if (usuarioPanel == null || usuarioPanel.isBlank()) {
                throw new SecurityException("Usuario no válido");
            }

            return;
        }

        if (!puedeGestionar(usuarioAppId)) {
            throw new SecurityException(SOLO_ADMIN);
        }
    }

    private TemaApp existente(Long id) {

        TemaApp tema = id == null ? null : temaAppDao.obtenerPorId(id);

        if (tema == null) {
            throw new IllegalArgumentException("El tema no existe");
        }

        return tema;
    }

    private static TemaApp validar(TemaAppRequest request) {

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

        TemaArranque elegido = TemaArranque.desde(request.getTema());

        if (elegido == null) {
            throw new IllegalArgumentException("El tema es obligatorio");
        }

        if (request.getFechaInicio() == null || request.getFechaFin() == null) {
            throw new IllegalArgumentException("Las fechas de inicio y de fin son obligatorias");
        }

        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la de inicio");
        }

        long dias = request.getFechaFin().toEpochDay() - request.getFechaInicio().toEpochDay() + 1;

        if (dias > MAXIMO_DIAS) {
            throw new IllegalArgumentException("Un tema no puede durar más de " + MAXIMO_DIAS + " días");
        }

        TemaApp tema = new TemaApp();

        tema.setNombre(nombre);
        tema.setTema(elegido);
        tema.setFechaInicio(request.getFechaInicio());
        tema.setFechaFin(request.getFechaFin());

        return tema;
    }

    private static TemaArranqueActivo activo(TemaApp tema) {
        return new TemaArranqueActivo(tema.getId(), tema.getTema(), tema.getNombre(), tema.getFechaInicio(),
                tema.getFechaFin());
    }

    /** El tema que gana en esa fecha entre los dados, o null. */
    private static TemaApp ganador(List<TemaApp> temas, LocalDate fecha) {
        return temas.stream().filter(t -> t.contiene(fecha)).min(MANDA_PRIMERO).orElse(null);
    }

    private static TemaAppResponse respuesta(TemaApp tema, List<TemaApp> todos, LocalDate hoy, TemaApp ganaHoy) {

        String estado = tema.contiene(hoy) ? "ACTIVO" : tema.getFechaInicio().isAfter(hoy) ? "PROXIMO" : "PASADO";

        // Oculto: ningún día del tema lo gana él (todos los cubre otro que manda antes)
        boolean oculto = true;

        for (LocalDate dia = tema.getFechaInicio(); !dia.isAfter(tema.getFechaFin()); dia = dia.plusDays(1)) {

            TemaApp gana = ganador(todos, dia);

            if (gana != null && gana.getId().equals(tema.getId())) {
                oculto = false;
                break;
            }
        }

        return new TemaAppResponse(tema.getId(), tema.getNombre(), tema.getTema().name(), tema.getTema().etiqueta(),
                tema.getFechaInicio(), tema.getFechaFin(), tema.dias(), estado, oculto,
                ganaHoy != null && ganaHoy.getId().equals(tema.getId()));
    }
}
