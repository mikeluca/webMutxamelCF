package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.PeriodoFestivoDao;
import com.mikedev.mutxamelcf.dao.SesionEntrenamientoDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.JustificacionFaltaEntrenamiento;
import com.mikedev.mutxamelcf.model.PeriodoFestivo;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.model.JustificacionFaltaRequest;
import com.mikedev.mutxamelcf.model.JustificacionFaltaResponse;
import com.mikedev.mutxamelcf.model.SesionEntrenamiento;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EntrenamientoService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@Service
public class SesionEntrenamientoServiceImpl implements SesionEntrenamientoService {

    private static final String ESTADO_FALTA_JUSTIFICADA = "FALTA_JUSTIFICADA";

    private final SesionEntrenamientoDao sesionEntrenamientoDao;
    private final HorarioEntrenamientoDao horarioEntrenamientoDao;
    private final JustificacionFaltaEntrenamientoDao justificacionFaltaEntrenamientoDao;
    private final EquipoGestionDao equipoGestionDao;
    private final UsuarioAppVinculoDao usuarioAppVinculoDao;
    private final ComunicacionService comunicacionService;
    private final EntrenamientoService entrenamientoService;
    private final TemporadaService temporadaService;
    private final Clock clock;
    private final TextosAvisos textos;
    private final IdiomasUsuarios idiomas;
    private final LimitadorAvisos limitadorAvisos;
    private final PeriodoFestivoDao periodoFestivoDao;

    /** Como mucho un aviso del mismo tipo por jugador y sesión en este tiempo. */
    static final Duration INTERVALO_AVISOS = Duration.ofMinutes(10);

    private static final String AVISO_RETIRADA = "RETIRADA";

    public SesionEntrenamientoServiceImpl(
            SesionEntrenamientoDao sesionEntrenamientoDao,
            HorarioEntrenamientoDao horarioEntrenamientoDao,
            JustificacionFaltaEntrenamientoDao justificacionFaltaEntrenamientoDao,
            EquipoGestionDao equipoGestionDao,
            UsuarioAppVinculoDao usuarioAppVinculoDao,
            ComunicacionService comunicacionService,
            EntrenamientoService entrenamientoService,
            TemporadaService temporadaService,
            Clock clock,
            TextosAvisos textos,
            IdiomasUsuarios idiomas,
            PeriodoFestivoDao periodoFestivoDao) {

        this.periodoFestivoDao = periodoFestivoDao;

        this.textos = textos;
        this.idiomas = idiomas;

        this.clock = clock;
        this.limitadorAvisos = new LimitadorAvisos(clock, INTERVALO_AVISOS);

        this.sesionEntrenamientoDao = sesionEntrenamientoDao;
        this.horarioEntrenamientoDao = horarioEntrenamientoDao;
        this.justificacionFaltaEntrenamientoDao = justificacionFaltaEntrenamientoDao;
        this.equipoGestionDao = equipoGestionDao;
        this.usuarioAppVinculoDao = usuarioAppVinculoDao;
        this.comunicacionService = comunicacionService;
        this.entrenamientoService = entrenamientoService;
        this.temporadaService = temporadaService;
    }

    @Override
    @Transactional
    public void generarSesiones(Long horarioId, LocalDate hasta) {

        HorarioEntrenamiento horario = horarioEntrenamientoDao.obtenerPorId(horarioId);

        if (horario == null || !horario.isActivo()) {
            return;
        }

        // Un horario de otra temporada (copiado o antiguo) no genera sesiones
        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

        if (activa != null && activa.getId() != null && horario.getTemporadaId() != null
                && !activa.getId().equals(horario.getTemporadaId())) {
            return;
        }

        if (hasta == null) {
            return;
        }

        /*
         * No se generan sesiones (ni sus entrenamientos) más allá del
         * final de la temporada activa.
         */
        LocalDate finTemporada = temporadaService.obtenerFechaFinTemporadaActiva();

        if (finTemporada != null && hasta.isAfter(finTemporada)) {
            hasta = finTemporada;
        }

        LocalDate ultimaGenerada = sesionEntrenamientoDao.obtenerUltimaFechaGenerada(horarioId);

        LocalDate hoy = LocalDate.now();

        LocalDate desde = ultimaGenerada != null && ultimaGenerada.plusDays(1).isAfter(hoy)
                ? ultimaGenerada.plusDays(1)
                : hoy;

        if (desde.isAfter(hasta)) {
            return;
        }

        crearSesionesFaltantes(horario, desde, hasta);
    }

    /**
     * Crea las sesiones del horario entre las dos fechas que no existen todavía (programadas ni canceladas: la clave única
     * HORARIO_ID + FECHA lo protege) y que no caen en un periodo festivo del equipo. Los festivos se piden de una vez para
     * todo el rango, no una consulta por fecha. Devuelve cuántas ha creado.
     */
    private int crearSesionesFaltantes(HorarioEntrenamiento horario, LocalDate desde, LocalDate hasta) {

        DayOfWeek diaSemana = DayOfWeek.of(horario.getDiaSemana());

        LocalDate fecha = primeraFechaConDia(desde, diaSemana);

        List<PeriodoFestivo> festivos = periodoFestivoDao.obtenerQueAfectanAEquipo(horario.getEquipoId(), desde, hasta);

        int creadas = 0;

        while (!fecha.isAfter(hasta)) {

            if (!esFestivo(festivos, fecha) && !sesionEntrenamientoDao.existePorHorarioYFecha(horario.getId(), fecha)) {

                SesionEntrenamiento sesion = new SesionEntrenamiento();

                sesion.setEquipoId(horario.getEquipoId());
                sesion.setHorarioId(horario.getId());
                sesion.setFecha(fecha);
                sesion.setHora(horario.getHora());
                sesion.setHoraFin(horario.getHoraFin());
                sesion.setLugar(horario.getLugar());
                sesion.setObservaciones(horario.getObservaciones());
                sesion.setEstado(SesionEntrenamiento.ESTADO_PROGRAMADA);

                sesionEntrenamientoDao.crear(sesion);

                entrenamientoService.crearAutomaticoParaSesion(
                        sesion.getId(),
                        sesion.getEquipoId(),
                        sesion.getFecha(),
                        resolverUsuarioAutorHorario(horario));

                creadas++;
            }

            fecha = fecha.plusWeeks(1);
        }

        return creadas;
    }

    private static boolean esFestivo(List<PeriodoFestivo> festivos, LocalDate fecha) {
        return festivos != null && festivos.stream().anyMatch(f -> f.contiene(fecha));
    }

    @Override
    @Transactional
    public int rellenarHuecos(List<Long> equipoIds, LocalDate desde, LocalDate hasta) {

        if (equipoIds == null || equipoIds.isEmpty() || desde == null || hasta == null) {
            return 0;
        }

        LocalDate hoy = LocalDate.now();

        // Nunca hacia atrás, ni más allá de la ventana de generación ni del final de la temporada activa
        LocalDate inicio = desde.isBefore(hoy) ? hoy : desde;
        LocalDate fin = hasta.isAfter(hoy.plusMonths(2)) ? hoy.plusMonths(2) : hasta;
        LocalDate finTemporada = temporadaService.obtenerFechaFinTemporadaActiva();

        if (finTemporada != null && fin.isAfter(finTemporada)) {
            fin = finTemporada;
        }

        if (inicio.isAfter(fin)) {
            return 0;
        }

        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

        int creadas = 0;

        for (Long equipoId : equipoIds) {

            for (HorarioEntrenamiento horario : horarioEntrenamientoDao.obtenerActivosPorEquipo(equipoId)) {

                // Un horario de otra temporada (copiado o antiguo) no genera sesiones
                if (activa != null && activa.getId() != null && horario.getTemporadaId() != null
                        && !activa.getId().equals(horario.getTemporadaId())) {
                    continue;
                }

                creadas += crearSesionesFaltantes(horario, inicio, fin);
            }
        }

        return creadas;
    }

    @Override
    @Transactional
    public SesionesQuitadasPorFestivo quitarPorFestivo(List<Long> equipoIds, LocalDate desde, LocalDate hasta,
            String nombreFestivo) {

        if (equipoIds == null || equipoIds.isEmpty() || desde == null || hasta == null) {
            return SesionesQuitadasPorFestivo.NINGUNA;
        }

        LocalDate hoy = LocalDate.now();
        LocalDate inicio = desde.isBefore(hoy) ? hoy : desde;

        if (inicio.isAfter(hasta)) {
            return SesionesQuitadasPorFestivo.NINGUNA;
        }

        // Solo las generadas por horario y todavía programadas: las sueltas y las ya canceladas no se tocan.
        List<SesionEntrenamiento> sesiones = sesionEntrenamientoDao.obtenerGeneradasProgramadasEnRango(equipoIds, inicio,
                hasta);

        if (sesiones.isEmpty()) {
            return SesionesQuitadasPorFestivo.NINGUNA;
        }

        return retirar(sesiones, "Festivo: " + nombreFestivo);
    }

    /**
     * Borra las sesiones sin actividad y cancela con el motivo las que la tienen (una falta justificada, la lista
     * revisada o con aviso enviado, o alguna asistencia distinta de PRESENTE). Lo usan los festivos y los cambios de horario.
     */
    private SesionesQuitadasPorFestivo retirar(List<SesionEntrenamiento> sesiones, String motivo) {

        if (sesiones.isEmpty()) {
            return SesionesQuitadasPorFestivo.NINGUNA;
        }

        Set<Long> conActividad = sesionEntrenamientoDao.obtenerIdsConActividad(
                sesiones.stream().map(SesionEntrenamiento::getId).toList());

        List<Long> aBorrar = new ArrayList<>();
        int canceladas = 0;
        java.util.Map<Long, List<LocalDate>> fechasPorEquipo = new java.util.LinkedHashMap<>();

        for (SesionEntrenamiento sesion : sesiones) {

            if (conActividad.contains(sesion.getId())) {

                // Se conservan las justificaciones; el ENTRENAMIENTO automático se quita, igual que al cancelar a mano.
                sesionEntrenamientoDao.cancelar(sesion.getId(), motivo);
                entrenamientoService.eliminarPorSesionEntrenamientoId(sesion.getId());
                canceladas++;

            } else {

                aBorrar.add(sesion.getId());
            }

            fechasPorEquipo.computeIfAbsent(sesion.getEquipoId(), id -> new ArrayList<>()).add(sesion.getFecha());
        }

        if (!aBorrar.isEmpty()) {

            // Sin actividad no hay justificaciones, pero se borra igual lo que cuelga de la sesión por la FK.
            justificacionFaltaEntrenamientoDao.eliminarPorSesionIds(aBorrar);

            for (Long sesionId : aBorrar) {
                entrenamientoService.eliminarPorSesionEntrenamientoId(sesionId);
            }

            sesionEntrenamientoDao.eliminarPorIds(aBorrar);
        }

        return new SesionesQuitadasPorFestivo(aBorrar.size(), canceladas, fechasPorEquipo);
    }

    private static LocalDate primeraFechaConDia(LocalDate desde, DayOfWeek diaSemana) {

        int diferencia = (diaSemana.getValue() - desde.getDayOfWeek().getValue() + 7) % 7;

        return desde.plusDays(diferencia);
    }

    /**
     * El ENTRENAMIENTO automático necesita un autor (USUARIO_ENTRENADOR_ID
     * es obligatorio). Como la generación de sesiones puede dispararse sin
     * ningún usuario en contexto (job mensual programado), usamos, en este
     * orden, el mismo criterio que RecordatorioResultadoPartidoScheduler
     * para su problema análogo: quien tocó por última vez este horario y,
     * si no hay ninguno, el primer coordinador disponible.
     */
    private Long resolverUsuarioAutorHorario(HorarioEntrenamiento horario) {

        if (horario.getUsuarioActualizoId() != null) {
            return horario.getUsuarioActualizoId();
        }

        List<Long> coordinadores = equipoGestionDao.obtenerCoordinadores();

        return coordinadores.isEmpty() ? null : coordinadores.get(0);
    }

    @Override
    @Transactional
    public void generarSesionesParaTodosLosHorarios() {

        LocalDate hasta = LocalDate.now().plusMonths(2);

        for (HorarioEntrenamiento horario : horarioEntrenamientoDao.obtenerTodosActivos()) {
            generarSesiones(horario.getId(), hasta);
        }
    }

    @Override
    @Transactional
    public SesionesQuitadasPorFestivo retirarFuturasPorHorario(Long horarioId, String motivo) {

        return retirar(futurasSinEmpezar(horarioId), motivo);
    }

    @Override
    @Transactional
    public int actualizarFuturasPorHorario(Long horarioId, String horaAntes, String horaFinAntes, String lugarAntes,
            String horaNueva, String horaFinNueva, String lugarNuevo) {

        int actualizadas = 0;

        for (SesionEntrenamiento sesion : futurasSinEmpezar(horarioId)) {

            // Editada a mano: su hora, su hora de fin o su lugar ya no son los del horario antes del cambio
            boolean sinEditar = HorasEntrenamiento.iguales(sesion.getHora(), horaAntes)
                    && HorasEntrenamiento.iguales(sesion.getHoraFin(), horaFinAntes)
                    && HorasEntrenamiento.iguales(sesion.getLugar(), lugarAntes);

            if (sinEditar) {
                sesion.setHora(horaNueva);
                sesion.setHoraFin(horaFinNueva);
                sesion.setLugar(lugarNuevo);
                sesionEntrenamientoDao.actualizar(sesion);
                actualizadas++;
            }
        }

        return actualizadas;
    }

    @Override
    @Transactional
    public int actualizarObservacionesFuturasPorHorario(Long horarioId, String observacionesAntes,
            String observacionesNuevas) {

        int actualizadas = 0;

        for (SesionEntrenamiento sesion : futurasSinEmpezar(horarioId)) {

            // Escritas a mano en la sesión: ya no son las del horario antes del cambio
            if (HorasEntrenamiento.iguales(sesion.getObservaciones(), observacionesAntes)) {
                sesion.setObservaciones(observacionesNuevas);
                sesionEntrenamientoDao.actualizar(sesion);
                actualizadas++;
            }
        }

        return actualizadas;
    }

    /** Sesiones PROGRAMADA del horario de hoy en adelante; las de hoy, solo si su hora aún no ha llegado. */
    private List<SesionEntrenamiento> futurasSinEmpezar(Long horarioId) {

        LocalDateTime ahora = LocalDateTime.now(clock);
        LocalDate hoy = ahora.toLocalDate();

        return sesionEntrenamientoDao.obtenerFuturasProgramadasPorHorario(horarioId, hoy).stream()
                .filter(s -> {
                    if (!s.getFecha().equals(hoy)) {
                        return true;
                    }
                    LocalTime hora = HoraTexto.leer(s.getHora());
                    return hora == null || hora.isAfter(ahora.toLocalTime());
                })
                .toList();
    }


    @Override
    @Transactional
    public SesionEntrenamientoResponse crear(Long usuarioAppId, SesionEntrenamientoCrearRequest request) {

        validarUsuario(usuarioAppId);

        if (request == null) {
            throw new IllegalArgumentException("La petición no puede ser nula");
        }

        if (request.getEquipoId() == null) {
            throw new IllegalArgumentException("El equipo es obligatorio");
        }

        if (request.getFecha() == null) {
            throw new IllegalArgumentException("La fecha es obligatoria");
        }

        if (!equipoGestionDao.existeEquipo(request.getEquipoId())) {
            throw new IllegalArgumentException("El equipo no existe");
        }

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, request.getEquipoId())) {
            throw new SecurityException("No tienes permiso para gestionar este equipo");
        }

        LocalDate finTemporada = temporadaService.obtenerFechaFinTemporadaActiva();

        if (finTemporada != null && request.getFecha().isAfter(finTemporada)) {
            throw new IllegalArgumentException(
                    "No se pueden crear entrenamientos después del final de la temporada ("
                            + finTemporada + ")");
        }

        SesionEntrenamiento sesion = new SesionEntrenamiento();

        sesion.setEquipoId(request.getEquipoId());
        sesion.setHorarioId(null);
        sesion.setFecha(request.getFecha());
        sesion.setHora(limpiar(request.getHora()));
        sesion.setHoraFin(HorasEntrenamiento.validarFin(sesion.getHora(), request.getHoraFin()));
        sesion.setLugar(LugaresEntrenamiento.normalizar(request.getLugar()));
        sesion.setObservaciones(ObservacionesEntrenamiento.limpiar(request.getObservaciones()));
        sesion.setEstado(SesionEntrenamiento.ESTADO_PROGRAMADA);

        sesion = sesionEntrenamientoDao.crear(sesion);

        entrenamientoService.crearAutomaticoParaSesion(
                sesion.getId(),
                sesion.getEquipoId(),
                sesion.getFecha(),
                usuarioAppId);

        SesionEntrenamientoResponse response = construirResponse(sesion, true);

        // En un festivo del equipo se permite, pero la app pide confirmación: se le dice cuál es.
        List<PeriodoFestivo> festivos = periodoFestivoDao.obtenerQueAfectanAEquipo(sesion.getEquipoId(),
                sesion.getFecha(), sesion.getFecha());

        if (!festivos.isEmpty()) {
            response.setEnFestivo(festivos.get(0).getNombre());
        }

        return response;
    }

    @Override
    @Transactional
    public SesionEntrenamientoResponse actualizar(Long usuarioAppId, Long sesionId,
            SesionEntrenamientoActualizarRequest request) {

        validarUsuario(usuarioAppId);

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, sesion.getEquipoId())) {
            throw new SecurityException("No tienes permiso para gestionar este equipo");
        }

        if (request != null) {
            sesion.setHora(limpiar(request.getHora()));
            sesion.setLugar(LugaresEntrenamiento.normalizar(request.getLugar()));

            // Las apps anteriores no envían observaciones: si el campo no viene se conservan; con null explícito se borran
            if (request.isObservacionesIndicadas()) {
                sesion.setObservaciones(ObservacionesEntrenamiento.limpiar(request.getObservaciones()));
            }

            if (request.isHoraFinIndicada()) {
                // Con valor se valida; con null explícito se borra
                sesion.setHoraFin(HorasEntrenamiento.validarFin(sesion.getHora(), limpiar(request.getHoraFin())));
            } else if (!HorasEntrenamiento.finValido(sesion.getHora(), sesion.getHoraFin())) {
                // Las apps que no envían horaFin conservan la que había, salvo que con la hora nueva ya no valga
                sesion.setHoraFin(null);
            }
        }

        sesionEntrenamientoDao.actualizar(sesion);

        return construirResponse(sesion, true);
    }

    @Override
    @Transactional
    public void cancelar(Long usuarioAppId, Long sesionId, String motivo) {

        validarUsuario(usuarioAppId);

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        String motivoLimpio = limpiar(motivo);

        if (motivoLimpio == null) {
            throw new IllegalArgumentException("El motivo de la cancelación es obligatorio");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, sesion.getEquipoId())) {
            throw new SecurityException("No tienes permiso para gestionar este equipo");
        }

        sesionEntrenamientoDao.cancelar(sesionId, motivoLimpio);

        sesion.setMotivoCancelacion(motivoLimpio);

        entrenamientoService.eliminarPorSesionEntrenamientoId(sesionId);

        generarNotificacionesCancelacion(sesion, usuarioAppId);
    }

    private void generarNotificacionesCancelacion(SesionEntrenamiento sesion, Long usuarioAppId) {

        String equipo = equipoGestionDao.obtenerNombreEquipo(sesion.getEquipoId());

        // El motivo lo escribe el entrenador y va en la bandeja y en el push, sin espacios ni puntos finales sobrantes.
        String motivo = TextosAvisos.sinPuntoFinal(sesion.getMotivoCancelacion());

        boolean conHora = sesion.getHora() != null && !sesion.getHora().isBlank();

        List<Long> jugadoresEquipo = equipoGestionDao.obtenerJugadoresPorEquipo(sesion.getEquipoId());

        for (Long jugadorId : jugadoresEquipo) {

            List<Long> usuariosDirectos = equipoGestionDao.obtenerUsuariosPorJugador(jugadorId);
            List<Long> usuariosFamiliares = equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(jugadorId);

            Set<Long> destinatariosUnicos = new HashSet<>();
            destinatariosUnicos.addAll(usuariosDirectos);
            destinatariosUnicos.addAll(usuariosFamiliares);

            for (Long usuarioId : destinatariosUnicos) {

                idiomas.crearPrivadaPorIdioma(comunicacionService, List.of(usuarioId), usuarioAppId, null,
                        idioma -> {
                            String base = conHora
                                    ? textos.texto(idioma, "entrenamientoCancelado.texto",
                                            "equipo", equipo, "fecha", textos.fecha(idioma, sesion.getFecha()),
                                            "hora", TextosConvocatoria.hora(textos, sesion.getHora()))
                                    : textos.texto(idioma, "entrenamientoCancelado.textoSinHora",
                                            "equipo", equipo, "fecha", textos.fecha(idioma, sesion.getFecha()));

                            return new TextoAviso(textos.texto(idioma, "entrenamientoCancelado.titulo"),
                                    textos.conMotivo(idioma, base, motivo));
                        });
            }
        }
    }

    @Override
    public SesionEntrenamientoResponse obtenerPorId(Long sesionId) {
        return obtenerPorId(null, sesionId);
    }

    @Override
    public SesionEntrenamientoResponse obtenerPorId(Long usuarioAppId, Long sesionId) {

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        return construirResponse(sesion, puedeVerObservaciones(usuarioAppId, sesion.getEquipoId()));
    }

    @Override
    public List<SesionEntrenamientoResponse> obtenerPorEquipoYRango(Long equipoId, LocalDate desde, LocalDate hasta) {
        return obtenerPorEquipoYRango(null, equipoId, desde, hasta);
    }

    @Override
    public List<SesionEntrenamientoResponse> obtenerPorEquipoYRango(Long usuarioAppId, Long equipoId, LocalDate desde,
            LocalDate hasta) {

        if (equipoId == null) {
            throw new IllegalArgumentException("El equipo es obligatorio");
        }

        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("El rango de fechas es obligatorio");
        }

        boolean ver = puedeVerObservaciones(usuarioAppId, equipoId);

        List<SesionEntrenamiento> sesiones = sesionEntrenamientoDao.obtenerPorEquipoYRango(equipoId, desde, hasta);

        List<SesionEntrenamientoResponse> respuesta = new ArrayList<>();

        for (SesionEntrenamiento sesion : sesiones) {
            respuesta.add(construirResponse(sesion, ver));
        }

        return respuesta;
    }

    @Override
    public List<SesionEntrenamientoResponse> obtenerPorEquipoYRangoParaJugador(
            Long usuarioAppId, Long equipoId, LocalDate desde, LocalDate hasta, Long jugadorId) {

        validarUsuario(usuarioAppId);

        if (jugadorId == null) {
            throw new IllegalArgumentException("El jugador es obligatorio");
        }

        if (!equipoGestionDao.perteneceJugadorAEquipo(jugadorId, equipoId)) {
            throw new IllegalArgumentException("El jugador no pertenece a este equipo");
        }

        if (!usuarioAppVinculoDao.tieneVinculoConJugador(usuarioAppId.intValue(), jugadorId)) {
            throw new SecurityException("No tienes permiso para consultar este jugador");
        }

        List<SesionEntrenamientoResponse> respuesta = obtenerPorEquipoYRango(usuarioAppId, equipoId, desde, hasta);

        LocalDate hoy = LocalDate.now();

        for (SesionEntrenamientoResponse sesion : respuesta) {

            JustificacionFaltaEntrenamiento justificacion = justificacionFaltaEntrenamientoDao
                    .obtenerPorSesionYJugador(sesion.getId(), jugadorId);

            if (justificacion != null) {
                sesion.setJustificado(true);
                sesion.setMotivoJustificacion(justificacion.getMotivo());
                sesion.setPuedeRetirarJustificacion(enPlazoParaRetirar(sesion.getEstado(), sesion.getFecha(),
                        sesion.getHora()));
            }

            /*
             * La asistencia se registra durante/después de la sesión: no
             * tiene sentido consultarla para una sesión futura (todo el
             * mundo sigue a PRESENTE por defecto, generado al crear la
             * sesión, y mostrarlo daría a entender que la sesión ya se
             * ha celebrado).
             */
            if (sesion.getFecha() != null && !sesion.getFecha().isAfter(hoy)) {
                sesion.setAsistencia(
                        entrenamientoService.obtenerEstadoAsistencia(sesion.getId(), jugadorId));
            }
        }

        return respuesta;
    }

    @Override
    @Transactional
    public JustificacionFaltaResponse justificar(Long usuarioAppId, Long sesionId, JustificacionFaltaRequest request) {

        validarUsuario(usuarioAppId);

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        if (request == null || request.getJugadorId() == null) {
            throw new IllegalArgumentException("El jugador es obligatorio");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        if (SesionEntrenamiento.ESTADO_CANCELADA.equals(sesion.getEstado())) {
            throw new IllegalArgumentException("No se puede justificar una falta para un entrenamiento cancelado");
        }

        if (sesion.getFecha() != null && sesion.getFecha().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("No se puede justificar una falta para un entrenamiento ya pasado");
        }

        if (!equipoGestionDao.perteneceJugadorAEquipo(request.getJugadorId(), sesion.getEquipoId())) {
            throw new IllegalArgumentException("El jugador no pertenece al equipo de este entrenamiento");
        }

        if (!usuarioAppVinculoDao.tieneVinculoConJugador(usuarioAppId.intValue(), request.getJugadorId())) {
            throw new SecurityException("No tienes permiso para justificar la falta de este jugador");
        }

        JustificacionFaltaEntrenamiento existente = justificacionFaltaEntrenamientoDao.obtenerPorSesionYJugador(
                sesionId, request.getJugadorId());

        String motivo = limpiar(request.getMotivo());

        JustificacionFaltaResponse respuesta;

        if (existente != null) {

            existente.setMotivo(motivo);
            existente.setUsuarioAppId(usuarioAppId);

            justificacionFaltaEntrenamientoDao.actualizar(existente);

            respuesta = construirResponseJustificacion(existente);

        } else {

            JustificacionFaltaEntrenamiento justificacion = new JustificacionFaltaEntrenamiento();

            justificacion.setSesionId(sesionId);
            justificacion.setJugadorId(request.getJugadorId());
            justificacion.setUsuarioAppId(usuarioAppId);
            justificacion.setMotivo(motivo);

            justificacion = justificacionFaltaEntrenamientoDao.crear(justificacion);

            respuesta = construirResponseJustificacion(justificacion);
        }

        /*
         * Sincronización best-effort del registro de asistencia (ver
         * EntrenamientoService.sincronizarEstadoPorJustificacion): la
         * justificación en sí ya ha quedado guardada por encima, así que
         * esto nunca debe hacer fallar la petición.
         */
        entrenamientoService.sincronizarEstadoPorJustificacion(
                sesionId, request.getJugadorId(), ESTADO_FALTA_JUSTIFICADA);

        generarNotificacionJustificacion(sesion, request.getJugadorId(), motivo, usuarioAppId);

        return respuesta;
    }

    /**
     * Avisa a los entrenadores del equipo de la sesión de que se ha
     * justificado (o actualizado) una falta, tanto si es una
     * justificación nueva como si se edita una ya existente.
     */
    private void generarNotificacionJustificacion(
            SesionEntrenamiento sesion, Long jugadorId, String motivo, Long usuarioAppId) {

        List<Long> entrenadores = equipoGestionDao.obtenerEntrenadoresPorEquipo(sesion.getEquipoId());

        if (entrenadores.isEmpty()) {
            return;
        }

        String equipo = equipoGestionDao.obtenerNombreEquipo(sesion.getEquipoId());
        String jugador = equipoGestionDao.obtenerNombreJugador(jugadorId);

        // El motivo lo escribe la familia: solo en la bandeja, nunca en el push.
        idiomas.crearPrivadaPorIdioma(comunicacionService, entrenadores, usuarioAppId, null, idioma -> {
            String base = textos.texto(idioma, "faltaJustificada.texto",
                    "jugador", jugador, "equipo", equipo, "fecha", textos.fecha(idioma, sesion.getFecha()));

            return new TextoAviso(textos.texto(idioma, "faltaJustificada.titulo"),
                    textos.conMotivo(idioma, base, motivo), base);
        });
    }

    @Override
    @Transactional
    public void retirarJustificacion(Long usuarioAppId, Long sesionId, Long jugadorId) {

        validarUsuario(usuarioAppId);

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        if (jugadorId == null) {
            throw new IllegalArgumentException("El jugador es obligatorio");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        // Mismas comprobaciones que al justificar; el vínculo, antes que nada del jugador.
        if (!usuarioAppVinculoDao.tieneVinculoConJugador(usuarioAppId.intValue(), jugadorId)) {
            throw new SecurityException("No tienes permiso para retirar la justificación de este jugador");
        }

        if (SesionEntrenamiento.ESTADO_CANCELADA.equals(sesion.getEstado())) {
            throw new IllegalArgumentException("El entrenamiento está cancelado");
        }

        if (!equipoGestionDao.perteneceJugadorAEquipo(jugadorId, sesion.getEquipoId())) {
            throw new IllegalArgumentException("El jugador no pertenece al equipo de este entrenamiento");
        }

        if (!enPlazoParaRetirar(sesion.getEstado(), sesion.getFecha(), sesion.getHora())) {
            throw new IllegalArgumentException(
                    "El plazo para retirar la justificación terminó al empezar el entrenamiento");
        }

        if (justificacionFaltaEntrenamientoDao.eliminarPorSesionYJugador(sesionId, jugadorId) == 0) {
            throw new IllegalArgumentException("El jugador no tiene una falta justificada en este entrenamiento");
        }

        // Si el entrenador ya revisó la lista, la asistencia no se toca.
        entrenamientoService.restaurarPresenteTrasRetirarJustificacion(sesionId, jugadorId);

        String clave = sesionId + ":" + jugadorId;

        if (!limitadorAvisos.permitir(clave, AVISO_RETIRADA)) {
            return;
        }

        generarNotificacionRetirada(sesion, jugadorId, usuarioAppId);

        // Se anota cuando la transacción ha confirmado: si se deshace, no consta ningún aviso enviado.
        Runnable registrar = () -> limitadorAvisos.registrar(clave, AVISO_RETIRADA);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    registrar.run();
                }
            });

        } else {

            registrar.run();
        }
    }

    /*
     * Hasta la hora de inicio de la sesión (Europe/Madrid, por el Clock); sin hora legible,
     * hasta las 00:00 de ese día. Una sesión cancelada ya no admite cambios.
     */
    private boolean enPlazoParaRetirar(String estado, LocalDate fecha, String hora) {

        if (fecha == null || SesionEntrenamiento.ESTADO_CANCELADA.equals(estado)) {
            return false;
        }

        LocalTime inicio = HoraTexto.leer(hora);

        LocalDateTime limite = fecha.atTime(inicio != null ? inicio : LocalTime.MIDNIGHT);

        return !LocalDateTime.now(clock).isAfter(limite);
    }

    private void generarNotificacionRetirada(SesionEntrenamiento sesion, Long jugadorId, Long usuarioAppId) {

        List<Long> entrenadores = new ArrayList<>(equipoGestionDao.obtenerEntrenadoresPorEquipo(sesion.getEquipoId()));

        // Quien retira puede ser también del cuerpo técnico: no se avisa a sí mismo.
        entrenadores.remove(usuarioAppId);

        if (entrenadores.isEmpty()) {
            return;
        }

        String jugador = equipoGestionDao.obtenerNombreJugador(jugadorId);

        // Sin motivo: ni en el contenido ni en el push (se ve en la pantalla bloqueada).
        idiomas.crearPrivadaPorIdioma(comunicacionService, entrenadores, usuarioAppId, null,
                idioma -> new TextoAviso(
                        textos.texto(idioma, "justificacionRetirada.titulo"),
                        textos.texto(idioma, "justificacionRetirada.texto",
                                "jugador", jugador, "fecha", textos.fecha(idioma, sesion.getFecha()))));
    }

    @Override
    public List<JustificacionFaltaResponse> obtenerJustificaciones(Long usuarioAppId, Long sesionId) {

        validarUsuario(usuarioAppId);

        if (sesionId == null) {
            throw new IllegalArgumentException("El ID de la sesión no es válido");
        }

        SesionEntrenamiento sesion = sesionEntrenamientoDao.obtenerPorId(sesionId);

        if (sesion == null) {
            throw new IllegalArgumentException("La sesión no existe");
        }

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, sesion.getEquipoId())) {
            throw new SecurityException("No tienes permiso para consultar las justificaciones de este equipo");
        }

        List<JustificacionFaltaEntrenamiento> justificaciones = justificacionFaltaEntrenamientoDao.obtenerPorSesion(
                sesionId);

        List<JustificacionFaltaResponse> respuesta = new ArrayList<>();

        for (JustificacionFaltaEntrenamiento justificacion : justificaciones) {
            respuesta.add(construirResponseJustificacion(justificacion));
        }

        return respuesta;
    }

    /**
     * Las observaciones solo las ven quienes gestionan el equipo (su cuerpo técnico, coordinación y ADMIN_APP): jugadores y
     * familias, aunque entrenen otro equipo, nunca. Sin usuario, tampoco.
     */
    private boolean puedeVerObservaciones(Long usuarioAppId, Long equipoId) {
        return usuarioAppId != null && equipoId != null && equipoGestionDao.puedeGestionarEquipo(usuarioAppId, equipoId);
    }

    private SesionEntrenamientoResponse construirResponse(SesionEntrenamiento sesion, boolean conObservaciones) {

        SesionEntrenamientoResponse response = new SesionEntrenamientoResponse();

        response.setId(sesion.getId());
        response.setEquipoId(sesion.getEquipoId());
        response.setEquipo(equipoGestionDao.obtenerNombreEquipo(sesion.getEquipoId()));
        response.setHorarioId(sesion.getHorarioId());
        response.setFecha(sesion.getFecha());
        response.setHora(sesion.getHora());
        response.setHoraFin(sesion.getHoraFin());
        response.setLugar(sesion.getLugar());
        response.setObservaciones(conObservaciones ? sesion.getObservaciones() : null);
        response.setEstado(sesion.getEstado());
        response.setMotivoCancelacion(sesion.getMotivoCancelacion());

        return response;
    }

    private JustificacionFaltaResponse construirResponseJustificacion(JustificacionFaltaEntrenamiento justificacion) {

        JustificacionFaltaResponse response = new JustificacionFaltaResponse();

        response.setId(justificacion.getId());
        response.setSesionId(justificacion.getSesionId());
        response.setJugadorId(justificacion.getJugadorId());
        response.setJugador(equipoGestionDao.obtenerNombreJugador(justificacion.getJugadorId()));
        response.setUsuarioAppId(justificacion.getUsuarioAppId());
        response.setMotivo(justificacion.getMotivo());
        response.setFechaCreacion(justificacion.getFechaCreacion());

        return response;
    }

    private void validarUsuario(Long usuarioAppId) {

        if (usuarioAppId == null || usuarioAppId <= 0) {
            throw new SecurityException("Usuario no válido");
        }
    }

    private String limpiar(String valor) {

        if (valor == null) {
            return null;
        }

        String resultado = valor.trim();

        return resultado.isEmpty() ? null : resultado;
    }

}
