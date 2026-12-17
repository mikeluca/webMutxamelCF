package com.mikedev.mutxamelcf.serviceimpl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioAvisoPendienteDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.model.EquipoDeHorario;
import com.mikedev.mutxamelcf.model.EquipoSinHorarioResponse;
import com.mikedev.mutxamelcf.model.HorarioClubResponse;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoResponse;
import com.mikedev.mutxamelcf.model.HorarioOperacionResponse;
import com.mikedev.mutxamelcf.model.ResumenHorario;
import com.mikedev.mutxamelcf.model.SesionesQuitadasPorFestivo;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@Service
public class HorarioEntrenamientoServiceImpl implements HorarioEntrenamientoService {

    /*
     * Ventana de generación: cada alta/edición de un horario mantiene
     * sus sesiones generadas hasta esta distancia en el futuro. El job
     * mensual programado (ver generarSesionesParaTodosLosHorarios) hace
     * lo mismo para todos los horarios activos, para que la ventana no
     * se quede corta con el paso del tiempo aunque nadie vuelva a tocar
     * el horario.
     */
    private static final long MESES_VENTANA_GENERACION = 2;

    static final String MENSAJE_SOLO_COORDINACION = "El horario semanal lo gestionan los coordinadores. "
            + "Puedes cancelar un entrenamiento o crear uno suelto.";

    static final String MOTIVO_CAMBIO_DE_HORARIO = "Cambio de horario";

    private final HorarioEntrenamientoDao horarioEntrenamientoDao;
    private final EquipoGestionDao equipoGestionDao;
    private final SesionEntrenamientoService sesionEntrenamientoService;
    private final HorarioAvisoPendienteDao horarioAvisoPendienteDao;
    private final TemporadaService temporadaService;
    private final Clock clock;

    public HorarioEntrenamientoServiceImpl(
            HorarioEntrenamientoDao horarioEntrenamientoDao,
            EquipoGestionDao equipoGestionDao,
            SesionEntrenamientoService sesionEntrenamientoService,
            HorarioAvisoPendienteDao horarioAvisoPendienteDao,
            TemporadaService temporadaService,
            Clock clock) {

        this.horarioEntrenamientoDao = horarioEntrenamientoDao;
        this.equipoGestionDao = equipoGestionDao;
        this.sesionEntrenamientoService = sesionEntrenamientoService;
        this.horarioAvisoPendienteDao = horarioAvisoPendienteDao;
        this.temporadaService = temporadaService;
        this.clock = clock;
    }

    // ---- Crear -----------------------------------------------------------------------------------------------------

    @Override
    @Transactional
    public HorarioEntrenamientoResponse crear(Long usuarioAppId, HorarioEntrenamientoCrearRequest request) {
        return crear(usuarioAppId, null, request).horario();
    }

    @Override
    @Transactional
    public HorarioOperacionResponse crear(Long usuarioAppId, String usuarioPanel,
            HorarioEntrenamientoCrearRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);
        validarRequest(request);

        if (!equipoGestionDao.existeEquipo(request.getEquipoId())) {
            throw new IllegalArgumentException("El equipo no existe");
        }

        String hora = request.getHora().trim();

        HorarioEntrenamiento horario = new HorarioEntrenamiento();

        horario.setEquipoId(request.getEquipoId());
        horario.setDiaSemana(request.getDiaSemana());
        horario.setHora(hora);
        horario.setHoraFin(HorasEntrenamiento.validarFinSemanal(hora, limpiar(request.getHoraFin())));
        String lugarNuevo = LugaresEntrenamiento.normalizar(request.getLugar());

        horario.setLugar(lugarNuevo);
        horario.setObservaciones(ObservacionesEntrenamiento.limpiar(request.getObservaciones()));
        horario.setZona(ZonaCampo.normalizar(request.getZona(), lugarNuevo));
        horario.setActivo(true);
        horario.setUsuarioActualizoId(usuarioAppId);
        horario.setFechaActualizacion(Timestamp.valueOf(LocalDateTime.now(clock)));

        horario = horarioEntrenamientoDao.crear(horario);

        sesionEntrenamientoService.generarSesiones(horario.getId(), ventanaGeneracion());

        marcarCambio(horario.getEquipoId());

        return new HorarioOperacionResponse(construirResponse(horario), ResumenHorario.NINGUNO);
    }

    // ---- Actualizar ------------------------------------------------------------------------------------------------

    @Override
    @Transactional
    public HorarioEntrenamientoResponse actualizar(Long usuarioAppId, Long horarioId,
            HorarioEntrenamientoActualizarRequest request) {
        return actualizar(usuarioAppId, null, horarioId, request).horario();
    }

    @Override
    @Transactional
    public HorarioOperacionResponse actualizar(Long usuarioAppId, String usuarioPanel, Long horarioId,
            HorarioEntrenamientoActualizarRequest request) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        if (horarioId == null || horarioId <= 0) {
            throw new IllegalArgumentException("El ID del horario no es válido");
        }

        validarRequestActualizacion(request);

        HorarioEntrenamiento horario = horarioEntrenamientoDao.obtenerPorId(horarioId);

        if (horario == null) {
            throw new IllegalArgumentException("El horario no existe");
        }

        exigirTemporadaActiva(horario);

        // Cómo estaba antes del cambio: las sesiones sin editar a mano son las que aún tienen estos valores
        int diaAntes = horario.getDiaSemana();
        String horaAntes = horario.getHora();
        String horaFinAntes = horario.getHoraFin();
        String lugarAntes = horario.getLugar();
        String observacionesAntes = horario.getObservaciones();
        String zonaAntes = horario.getZona();
        boolean activoAntes = horario.isActivo();

        String horaNueva = request.getHora().trim();
        String horaFinNueva;

        if (request.isHoraFinIndicada()) {
            // Con valor se valida; con null explícito se borra
            horaFinNueva = HorasEntrenamiento.validarFinSemanal(horaNueva, limpiar(request.getHoraFin()));
        } else {
            // Las apps 1.0.17 y 1.0.18 no la envían: se conserva la que tenía, salvo que con la hora nueva ya no valga
            // o quede fuera de la franja del horario semanal
            HorasEntrenamiento.validarFranjaSemanal(horaNueva, null);
            horaFinNueva = HorasEntrenamiento.finValidoSemanal(horaNueva, horaFinAntes) ? horaFinAntes : null;
        }

        String lugarNuevo = LugaresEntrenamiento.normalizar(request.getLugar());

        // Las apps 1.0.17 y 1.0.18 no envían observaciones: si el campo no viene se conservan; con null explícito se borran
        String observacionesNuevas = request.isObservacionesIndicadas()
                ? ObservacionesEntrenamiento.limpiar(request.getObservaciones())
                : observacionesAntes;

        // La zona: si no viene se conserva; con null explícito se borra; y sin el lugar Els Oms Fútbol no hay zona
        String zonaNueva = ZonaCampo.normalizar(request.isZonaIndicada() ? request.getZona() : zonaAntes, lugarNuevo);
        boolean seguiraActivo = Boolean.TRUE.equals(request.getActivo());

        boolean diaCambia = request.getDiaSemana() != diaAntes;
        boolean horarioCambia = !HorasEntrenamiento.iguales(horaNueva, horaAntes)
                || !HorasEntrenamiento.iguales(horaFinNueva, horaFinAntes)
                || !HorasEntrenamiento.iguales(lugarNuevo, lugarAntes);

        // Cada cosa se compara por separado: cambiar solo las observaciones no es un cambio de horario (ni avisa)
        boolean observacionesCambian = !HorasEntrenamiento.iguales(observacionesNuevas, observacionesAntes);

        horario.setDiaSemana(request.getDiaSemana());
        horario.setHora(horaNueva);
        horario.setHoraFin(horaFinNueva);
        horario.setLugar(lugarNuevo);
        horario.setObservaciones(observacionesNuevas);
        horario.setZona(zonaNueva);
        horario.setActivo(seguiraActivo);
        horario.setUsuarioActualizoId(usuarioAppId);
        horario.setFechaActualizacion(Timestamp.valueOf(LocalDateTime.now(clock)));

        horarioEntrenamientoDao.actualizar(horario);

        /*
         * Cambia el día o se desactiva: las sesiones futuras PROGRAMADA ya no representan el horario. Las que no tienen
         * actividad se borran (no ha ocurrido nada que cancelar: las familias no ven "cancelados" que nunca existieron) y
         * las que sí la tienen se cancelan. Cambian la hora, la de fin o el lugar con el mismo día: se actualizan las
         * futuras que nadie ha editado a mano. Después, si sigue activo, se rellena la ventana de 2 meses (respetando
         * los festivos).
         */
        ResumenHorario resumen;

        if (!seguiraActivo || diaCambia) {

            SesionesQuitadasPorFestivo quitadas = sesionEntrenamientoService.retirarFuturasPorHorario(horarioId,
                    MOTIVO_CAMBIO_DE_HORARIO);

            resumen = new ResumenHorario(0, quitadas.borradas(), quitadas.canceladas());

        } else if (horarioCambia) {

            int actualizadas = sesionEntrenamientoService.actualizarFuturasPorHorario(horarioId, horaAntes, horaFinAntes,
                    lugarAntes, horaNueva, horaFinNueva, lugarNuevo);

            resumen = new ResumenHorario(actualizadas, 0, 0);

        } else if (observacionesCambian) {

            // Solo cambian las observaciones: las sesiones sin tocar a mano pasan a las nuevas, sin aviso de horario
            int actualizadas = sesionEntrenamientoService.actualizarObservacionesFuturasPorHorario(horarioId,
                    observacionesAntes, observacionesNuevas);

            resumen = new ResumenHorario(actualizadas, 0, 0);

        } else {

            resumen = ResumenHorario.NINGUNO;
        }

        // Cambian hora, fin o lugar a la vez que las observaciones: las observaciones se actualizan aparte
        if (horarioCambia && observacionesCambian && seguiraActivo && !diaCambia) {
            sesionEntrenamientoService.actualizarObservacionesFuturasPorHorario(horarioId, observacionesAntes,
                    observacionesNuevas);
        }

        if (seguiraActivo) {
            sesionEntrenamientoService.generarSesiones(horarioId, ventanaGeneracion());
        }

        if (diaCambia || horarioCambia || activoAntes != seguiraActivo) {
            marcarCambio(horario.getEquipoId());
        }

        return new HorarioOperacionResponse(construirResponse(horario), resumen);
    }

    // ---- Eliminar --------------------------------------------------------------------------------------------------

    @Override
    @Transactional
    public void eliminar(Long usuarioAppId, Long horarioId) {
        eliminar(usuarioAppId, null, horarioId);
    }

    @Override
    @Transactional
    public HorarioOperacionResponse eliminar(Long usuarioAppId, String usuarioPanel, Long horarioId) {

        exigirPermiso(usuarioAppId, usuarioPanel);

        if (horarioId == null || horarioId <= 0) {
            throw new IllegalArgumentException("El ID del horario no es válido");
        }

        HorarioEntrenamiento horario = horarioEntrenamientoDao.obtenerPorId(horarioId);

        if (horario == null) {
            throw new IllegalArgumentException("El horario no existe");
        }

        exigirTemporadaActiva(horario);

        // Ya estaba inactivo: no hay nada que cambiar, ni sesiones que retirar ni aviso que dar
        if (!horario.isActivo()) {
            return new HorarioOperacionResponse(null, ResumenHorario.NINGUNO);
        }

        horario.setActivo(false);
        horario.setUsuarioActualizoId(usuarioAppId);
        horario.setFechaActualizacion(Timestamp.valueOf(LocalDateTime.now(clock)));

        horarioEntrenamientoDao.actualizar(horario);

        SesionesQuitadasPorFestivo quitadas = sesionEntrenamientoService.retirarFuturasPorHorario(horarioId,
                MOTIVO_CAMBIO_DE_HORARIO);

        marcarCambio(horario.getEquipoId());

        return new HorarioOperacionResponse(null, new ResumenHorario(0, quitadas.borradas(), quitadas.canceladas()));
    }

    // ---- Consultas -------------------------------------------------------------------------------------------------

    @Override
    public List<HorarioEntrenamientoResponse> obtenerActivosPorEquipo(Long usuarioAppId, Long equipoId) {

        validarUsuario(usuarioAppId);

        if (equipoId == null || equipoId <= 0) {
            throw new IllegalArgumentException("El ID del equipo no es válido");
        }

        if (!equipoGestionDao.existeEquipo(equipoId)) {
            throw new IllegalArgumentException("El equipo no existe");
        }

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, equipoId)) {
            throw new SecurityException("No tienes permiso para consultar este equipo");
        }

        List<HorarioEntrenamiento> horarios = horarioEntrenamientoDao.obtenerActivosPorEquipo(equipoId);

        List<HorarioEntrenamientoResponse> respuesta = new ArrayList<>();

        for (HorarioEntrenamiento horario : horarios) {
            respuesta.add(construirResponse(horario));
        }

        return respuesta;
    }

    @Override
    public CuadranteClubResponse obtenerCuadranteClub(Long usuarioAppId, Long temporadaId) {

        validarUsuario(usuarioAppId);

        if (!equipoGestionDao.esCoordinadorOAdmin(usuarioAppId)) {
            throw new SecurityException("Solo los coordinadores pueden ver el cuadrante de horarios del club");
        }

        return cuadranteClub(temporadaId);
    }

    @Override
    public CuadranteClubResponse cuadranteClub(Long temporadaId) {

        TemporadaDTO temporada = temporadaId == null ? temporadaService.obtenerTemporadaActiva()
                : temporadaService.obtenerPorId(temporadaId);

        if (temporada == null) {
            throw new IllegalArgumentException(
                    temporadaId == null ? "No hay ninguna temporada activa" : "La temporada no existe");
        }

        Long id = temporada.getId();

        // El orden del club: el de los listados de equipos (deporte, orden, nombre)
        List<EquipoDeHorario> equipos = horarioEntrenamientoDao.obtenerEquiposDeTemporada(id);
        Map<Long, Integer> posicion = new HashMap<>();
        Map<Long, EquipoDeHorario> porId = new HashMap<>();

        for (EquipoDeHorario equipo : equipos) {
            posicion.put(equipo.id(), posicion.size() + 1);
            porId.put(equipo.id(), equipo);
        }

        List<HorarioEntrenamiento> horarios = horarioEntrenamientoDao.obtenerPorTemporada(id);
        Set<Long> conHorarioActivo = new HashSet<>();
        List<HorarioClubResponse> filas = new ArrayList<>();

        for (HorarioEntrenamiento h : horarios) {

            EquipoDeHorario equipo = porId.get(h.getEquipoId());

            if (h.isActivo()) {
                conHorarioActivo.add(h.getEquipoId());
            }

            filas.add(new HorarioClubResponse(h.getId(), h.getEquipoId(), equipo == null ? null : equipo.nombre(),
                    equipo == null ? null : equipo.categoria(), posicion.getOrDefault(h.getEquipoId(), Integer.MAX_VALUE),
                    h.getDiaSemana(), h.getHora(), h.getHoraFin(), h.getLugar(), h.getObservaciones(), h.getZona(), h.isActivo()));
        }

        filas.sort(Comparator.comparingInt(HorarioClubResponse::ordenEquipo)
                .thenComparing(HorarioClubResponse::diaSemana)
                .thenComparing(HorarioClubResponse::hora, Comparator.nullsLast(Comparator.naturalOrder())));

        List<EquipoSinHorarioResponse> sinHorario = equipos.stream()
                .filter(e -> e.activo() && !conHorarioActivo.contains(e.id()))
                .map(e -> new EquipoSinHorarioResponse(e.id(), e.nombre(), e.categoria())).toList();

        return new CuadranteClubResponse(id, filas, sinHorario, horarioEntrenamientoDao.obtenerLugaresDeTemporada(id));
    }

    @Override
    public boolean puedeGestionarHorario(Long usuarioAppId) {
        return usuarioAppId != null && usuarioAppId > 0 && equipoGestionDao.esCoordinadorOAdmin(usuarioAppId);
    }

    // ---- Utilidades ------------------------------------------------------------------------------------------------

    static final String MENSAJE_SOLO_TEMPORADA_ACTIVA = "Solo se puede cambiar el horario de la temporada activa.";

    /** Los horarios de una temporada pasada (o de una futura) solo se consultan. */
    private void exigirTemporadaActiva(HorarioEntrenamiento horario) {

        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

        if (activa != null && horario.getTemporadaId() != null && !horario.getTemporadaId().equals(activa.getId())) {
            throw new IllegalArgumentException(MENSAJE_SOLO_TEMPORADA_ACTIVA);
        }
    }

    /** Un cambio del horario semanal: el equipo recibirá un solo aviso unos minutos después del último cambio. */
    private void marcarCambio(Long equipoId) {
        horarioAvisoPendienteDao.marcar(equipoId, Timestamp.valueOf(LocalDateTime.now(clock)));
    }

    // Crear, editar y borrar el horario semanal: coordinadores y ADMIN_APP desde la app; el panel ya pasó la seguridad web
    private void exigirPermiso(Long usuarioAppId, String usuarioPanel) {

        if (usuarioAppId == null) {

            if (usuarioPanel == null || usuarioPanel.isBlank()) {
                throw new SecurityException("Usuario no válido");
            }

            return;
        }

        validarUsuario(usuarioAppId);

        if (!equipoGestionDao.esCoordinadorOAdmin(usuarioAppId)) {
            throw new SecurityException(MENSAJE_SOLO_COORDINACION);
        }
    }

    private LocalDate ventanaGeneracion() {
        return LocalDate.now(clock).plusMonths(MESES_VENTANA_GENERACION);
    }

    private HorarioEntrenamientoResponse construirResponse(HorarioEntrenamiento horario) {

        HorarioEntrenamientoResponse response = new HorarioEntrenamientoResponse();

        response.setId(horario.getId());
        response.setEquipoId(horario.getEquipoId());
        response.setEquipo(equipoGestionDao.obtenerNombreEquipo(horario.getEquipoId()));
        response.setDiaSemana(horario.getDiaSemana());
        response.setHora(horario.getHora());
        response.setHoraFin(horario.getHoraFin());
        response.setLugar(horario.getLugar());
        response.setObservaciones(horario.getObservaciones());
        response.setZona(horario.getZona());
        response.setActivo(horario.isActivo());

        return response;
    }

    private void validarRequest(HorarioEntrenamientoCrearRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("La petición no puede ser nula");
        }

        if (request.getEquipoId() == null) {
            throw new IllegalArgumentException("El equipo es obligatorio");
        }

        validarDiaSemana(request.getDiaSemana());

        if (request.getHora() == null || request.getHora().isBlank()) {
            throw new IllegalArgumentException("La hora es obligatoria");
        }
    }

    private void validarRequestActualizacion(HorarioEntrenamientoActualizarRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("La petición no puede ser nula");
        }

        validarDiaSemana(request.getDiaSemana());

        if (request.getHora() == null || request.getHora().isBlank()) {
            throw new IllegalArgumentException("La hora es obligatoria");
        }

        if (request.getActivo() == null) {
            throw new IllegalArgumentException("El campo activo es obligatorio");
        }
    }

    private void validarDiaSemana(Integer diaSemana) {

        if (diaSemana == null || diaSemana < 1 || diaSemana > 7) {
            throw new IllegalArgumentException("El día de la semana debe estar entre 1 (lunes) y 7 (domingo)");
        }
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
