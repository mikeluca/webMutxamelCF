package com.mikedev.mutxamelcf.serviceimpl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioBorradorDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.CambioHorario;
import com.mikedev.mutxamelcf.model.CambiosDeEquipo;
import com.mikedev.mutxamelcf.model.ComparacionBorrador;
import com.mikedev.mutxamelcf.model.CuadranteBorradorResponse;
import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.model.DatosHorario;
import com.mikedev.mutxamelcf.model.EquipoDeHorario;
import com.mikedev.mutxamelcf.model.EquipoSinHorarioResponse;
import com.mikedev.mutxamelcf.model.HorarioBorrador;
import com.mikedev.mutxamelcf.model.HorarioBorradorFila;
import com.mikedev.mutxamelcf.model.HorarioClubResponse;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioOperacionResponse;
import com.mikedev.mutxamelcf.model.ResultadoCarga;
import com.mikedev.mutxamelcf.model.ResumenHorario;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioBorradorService;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

@Service
public class HorarioBorradorServiceImpl implements HorarioBorradorService {

    static final String MENSAJE_BORRADOR_OTRA_TEMPORADA = "El borrador es de otra temporada: descártalo.";
    static final String MENSAJE_BORRADOR_CAMBIADO = "El borrador ha cambiado mientras tanto: recarga la página.";

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final HorarioBorradorDao borradorDao;
    private final HorarioEntrenamientoDao horarioDao;
    private final EquipoGestionDao equipoGestionDao;
    private final HorarioEntrenamientoService horarioService;
    private final TemporadaService temporadaService;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    public HorarioBorradorServiceImpl(HorarioBorradorDao borradorDao, HorarioEntrenamientoDao horarioDao,
            EquipoGestionDao equipoGestionDao, HorarioEntrenamientoService horarioService,
            TemporadaService temporadaService, PlatformTransactionManager transactionManager, Clock clock) {

        this.borradorDao = borradorDao;
        this.horarioDao = horarioDao;
        this.equipoGestionDao = equipoGestionDao;
        this.horarioService = horarioService;
        this.temporadaService = temporadaService;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    // ---- Lo que enseña el panel -------------------------------------------------------------------------------------

    @Override
    public CuadranteBorradorResponse cuadrante(Long temporadaId) {

        CuadranteClubResponse publicado = horarioService.cuadranteClub(temporadaId);
        List<HorarioBorradorFila> publicados = publicados(publicado);

        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();
        boolean esActiva = activa != null && activa.getId().equals(publicado.temporadaId());

        if (!esActiva) {
            return new CuadranteBorradorResponse(publicado.temporadaId(), false, false, 0, null, null, publicados,
                    publicados, publicado.equiposSinHorario(), publicado.lugares());
        }

        List<HorarioBorrador> filas = borradorDao.obtenerPorTemporada(activa.getId());
        boolean deOtraTemporada = borradorDao.contarDeOtrasTemporadas(activa.getId()) > 0;

        if (filas.isEmpty()) {
            return new CuadranteBorradorResponse(activa.getId(), false, deOtraTemporada, 0, null, null, publicados,
                    publicados, publicado.equiposSinHorario(), publicado.lugares());
        }

        Contexto contexto = contexto(activa.getId());
        List<Calculo> calculos = calcular(filas, contexto.publicados());

        List<HorarioBorradorFila> horarios = new ArrayList<>();
        Set<Long> conHorarioActivo = new HashSet<>();
        Set<String> lugares = new TreeSet<>(publicado.lugares());
        int cambios = 0;

        for (Calculo c : calculos) {

            HorarioBorrador f = c.fila();
            EquipoDeHorario equipo = contexto.equipos().get(f.getEquipoId());

            // Una fila copiada y sin tocar en el panel sigue a la app: se pinta con lo publicado ahora, no con lo copiado
            HorarioEntrenamiento p = !f.isEditado() && f.getHorarioId() != null ? c.publicado() : null;
            Integer dia = p != null ? p.getDiaSemana() : f.getDiaSemana();
            String hora = p != null ? p.getHora() : f.getHora();
            String horaFin = p != null ? p.getHoraFin() : f.getHoraFin();
            String lugar = p != null ? p.getLugar() : f.getLugar();
            String observaciones = p != null ? p.getObservaciones() : f.getObservaciones();
            String zona = p != null ? p.getZona() : f.getZona();
            boolean activo = p != null ? p.isActivo() : f.isActivo();

            horarios.add(new HorarioBorradorFila(f.getId(), f.getHorarioId(), f.getEquipoId(), nombre(equipo, f),
                    equipo == null ? null : equipo.categoria(),
                    contexto.posicion().getOrDefault(f.getEquipoId(), Integer.MAX_VALUE), dia, hora,
                    horaFin, lugar, observaciones, zona, activo, c.estado(),
                    c.cambiadoEnApp() && !HorarioBorradorFila.SIN_CAMBIOS.equals(c.estado()),
                    c.publicado() == null || HorarioBorradorFila.SIN_CAMBIOS.equals(c.estado()) ? null
                            : datos(c.publicado())));

            if (activo && !f.isBorrado()) {
                conHorarioActivo.add(f.getEquipoId());
            }

            if (lugar != null && !lugar.isBlank()) {
                lugares.add(lugar);
            }

            if (!HorarioBorradorFila.SIN_CAMBIOS.equals(c.estado())) {
                cambios++;
            }
        }

        horarios.sort(Comparator.comparingInt(HorarioBorradorFila::ordenEquipo)
                .thenComparing(HorarioBorradorFila::diaSemana)
                .thenComparing(HorarioBorradorFila::hora, Comparator.nullsLast(Comparator.naturalOrder())));

        List<EquipoSinHorarioResponse> sinHorario = contexto.listaEquipos().stream()
                .filter(e -> e.activo() && !conHorarioActivo.contains(e.id()))
                .map(e -> new EquipoSinHorarioResponse(e.id(), e.nombre(), e.categoria())).toList();

        HorarioBorrador ultima = filas.stream()
                .max(Comparator.comparing(HorarioBorrador::getFechaActualizacion,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);

        return new CuadranteBorradorResponse(activa.getId(), true, deOtraTemporada, cambios,
                ultima == null ? null : ultima.getUsuarioPanel(),
                ultima == null || ultima.getFechaActualizacion() == null ? null
                        : FECHA_HORA.format(ultima.getFechaActualizacion().toLocalDateTime()),
                horarios, publicados, sinHorario, new ArrayList<>(lugares));
    }

    // ---- Cambios en el borrador (nada llega a la app) ----------------------------------------------------------------

    @Override
    public void guardar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId, Long equipoId,
            Integer diaSemana, String hora, String horaFin, String lugar, String observaciones,
            String zona, boolean activo) {

        exigirUsuario(usuarioPanel);
        TemporadaDTO activa = exigirActiva(temporadaId);

        // Las mismas reglas que HorarioEntrenamientoServiceImpl
        if (diaSemana == null || diaSemana < 1 || diaSemana > 7) {
            throw new IllegalArgumentException("El día de la semana debe estar entre 1 (lunes) y 7 (domingo)");
        }

        if (hora == null || hora.isBlank()) {
            throw new IllegalArgumentException("La hora es obligatoria");
        }

        String horaLimpia = hora.trim();

        if (HoraTexto.leer(horaLimpia) == null) {
            throw new IllegalArgumentException("La hora no es válida (usa el formato HH:mm)");
        }

        String fin = HorasEntrenamiento.validarFinSemanal(horaLimpia, limpiar(horaFin));
        String lugarFinal = LugaresEntrenamiento.normalizar(lugar);
        String observacionesFinal = ObservacionesEntrenamiento.limpiar(observaciones);
        String zonaFinal = ZonaCampo.normalizar(zona, lugarFinal);

        enTransaccion(() -> {

            Timestamp ahora = ahora();
            HorarioBorrador fila = filaParaCambiar(usuarioPanel, activa, borradorId, horarioId, ahora);

            if (fila == null) {

                if (equipoId == null) {
                    throw new IllegalArgumentException("El equipo es obligatorio");
                }

                if (!equipoGestionDao.existeEquipo(equipoId)) {
                    throw new IllegalArgumentException("El equipo no existe");
                }

                fila = new HorarioBorrador();
                fila.setTemporadaId(activa.getId());
                fila.setEquipoId(equipoId);
            }

            fila.setDiaSemana(diaSemana);
            fila.setHora(horaLimpia);
            fila.setHoraFin(fin);
            fila.setLugar(lugarFinal);
            fila.setObservaciones(observacionesFinal);
            fila.setZona(zonaFinal);
            fila.setActivo(activo);
            fila.setBorrado(false);
            fila.setEditado(true);
            fila.setUsuarioPanel(usuarioPanel);
            fila.setFechaActualizacion(ahora);

            if (fila.getId() == null) {
                borradorDao.crear(fila);
            } else {
                borradorDao.actualizar(fila);
            }

            return null;
        });
    }

    @Override
    public void borrar(String usuarioPanel, Long temporadaId, Long borradorId, Long horarioId) {

        exigirUsuario(usuarioPanel);
        TemporadaDTO activa = exigirActiva(temporadaId);

        if (borradorId == null && horarioId == null) {
            throw new IllegalArgumentException("Indica el horario que quieres borrar");
        }

        enTransaccion(() -> {

            Timestamp ahora = ahora();
            HorarioBorrador fila = filaParaCambiar(usuarioPanel, activa, borradorId, horarioId, ahora);

            if (fila.getHorarioId() == null) {
                // Nuevo del borrador: no hay nada publicado que quitar
                borradorDao.eliminar(fila.getId());
            } else {
                fila.setBorrado(true);
                fila.setEditado(true);
                fila.setUsuarioPanel(usuarioPanel);
                fila.setFechaActualizacion(ahora);
                borradorDao.actualizar(fila);
            }

            return null;
        });
    }

    @Override
    public void recuperar(String usuarioPanel, Long temporadaId, Long borradorId) {

        exigirUsuario(usuarioPanel);
        TemporadaDTO activa = exigirActiva(temporadaId);

        if (borradorId == null) {
            throw new IllegalArgumentException("Indica el horario que quieres recuperar");
        }

        enTransaccion(() -> {

            HorarioBorrador fila = borradorDao.obtenerPorId(borradorId);

            if (fila == null || !activa.getId().equals(fila.getTemporadaId())) {
                throw new IllegalArgumentException(MENSAJE_BORRADOR_CAMBIADO);
            }

            fila.setBorrado(false);
            fila.setEditado(true);
            fila.setUsuarioPanel(usuarioPanel);
            fila.setFechaActualizacion(ahora());
            borradorDao.actualizar(fila);

            return null;
        });
    }

    @Override
    public int descartar(String usuarioPanel) {

        exigirUsuario(usuarioPanel);

        return enTransaccion(borradorDao::eliminarTodos);
    }

    /**
     * La fila que se va a cambiar. Con {@code borradorId} es esa fila; si no, la del horario publicado (el primer
     * cambio copia antes todo lo publicado); sin ninguno, nulo (un horario nuevo; el primer cambio también copia).
     */
    private HorarioBorrador filaParaCambiar(String usuarioPanel, TemporadaDTO activa, Long borradorId, Long horarioId,
            Timestamp ahora) {

        if (borradorDao.contarDeOtrasTemporadas(activa.getId()) > 0) {
            throw new IllegalArgumentException(MENSAJE_BORRADOR_OTRA_TEMPORADA);
        }

        if (borradorId != null) {

            HorarioBorrador fila = borradorDao.obtenerPorId(borradorId);

            if (fila == null || !activa.getId().equals(fila.getTemporadaId())) {
                throw new IllegalArgumentException(MENSAJE_BORRADOR_CAMBIADO);
            }

            refrescarSiNoEditada(fila);

            return fila;
        }

        if (borradorDao.obtenerPorTemporada(activa.getId()).isEmpty()) {
            borradorDao.copiarPublicados(activa.getId(), usuarioPanel, ahora);
        }

        if (horarioId == null) {
            return null;
        }

        HorarioBorrador fila = borradorDao.obtenerPorHorarioId(horarioId);

        if (fila == null) {
            throw new IllegalArgumentException("Ese horario se creó en la app después de empezar el borrador. "
                    + "Carga o descarta el borrador para poder cambiarlo.");
        }

        refrescarSiNoEditada(fila);

        return fila;
    }

    /**
     * Al tocar por primera vez una fila copiada y sin tocar, antes de aplicar el cambio se pone al día con lo publicado ahora
     * (y su fecha de actualización como base): el punto de partida es lo que la persona veía en el cuadrante.
     */
    private void refrescarSiNoEditada(HorarioBorrador fila) {

        if (fila.isEditado() || fila.getHorarioId() == null) {
            return;
        }

        HorarioEntrenamiento publicado = horarioDao.obtenerPorId(fila.getHorarioId());

        if (publicado == null || !fila.getTemporadaId().equals(publicado.getTemporadaId())) {
            throw new IllegalArgumentException(MENSAJE_BORRADOR_CAMBIADO);
        }

        fila.setDiaSemana(publicado.getDiaSemana());
        fila.setHora(publicado.getHora());
        fila.setHoraFin(publicado.getHoraFin());
        fila.setLugar(publicado.getLugar());
        fila.setObservaciones(publicado.getObservaciones());
        fila.setZona(publicado.getZona());
        fila.setActivo(publicado.isActivo());
        fila.setBaseFechaActualizacion(publicado.getFechaActualizacion());
    }

    // ---- Comparar con lo publicado ---------------------------------------------------------------------------------

    @Override
    public ComparacionBorrador comparar() {

        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

        if (activa == null) {
            throw new IllegalArgumentException("No hay ninguna temporada activa");
        }

        boolean deOtraTemporada = borradorDao.contarDeOtrasTemporadas(activa.getId()) > 0;
        List<HorarioBorrador> filas = borradorDao.obtenerPorTemporada(activa.getId());

        if (filas.isEmpty()) {
            return new ComparacionBorrador(activa.getId(), false, deOtraTemporada, 0, 0, 0, 0, List.of(), List.of());
        }

        Contexto contexto = contexto(activa.getId());
        List<Calculo> calculos = calcular(filas, contexto.publicados());

        Map<Long, List<CambioHorario>> porEquipo = new LinkedHashMap<>();
        int nuevos = 0, modificados = 0, borrados = 0, conflictos = 0;

        for (Calculo c : calculos) {

            HorarioBorrador f = c.fila();

            if (HorarioBorradorFila.SIN_CAMBIOS.equals(c.estado())) {
                continue;
            }

            String tipo = switch (c.estado()) {
                case HorarioBorradorFila.NUEVO -> CambioHorario.NUEVO;
                case HorarioBorradorFila.BORRADO -> CambioHorario.BORRADO;
                default -> CambioHorario.MODIFICADO;
            };

            switch (tipo) {
                case CambioHorario.NUEVO -> nuevos++;
                case CambioHorario.BORRADO -> borrados++;
                default -> modificados++;
            }

            if (c.cambiadoEnApp()) {
                conflictos++;
            }

            EquipoDeHorario equipo = contexto.equipos().get(f.getEquipoId());

            porEquipo.computeIfAbsent(f.getEquipoId(), k -> new ArrayList<>())
                    .add(new CambioHorario(tipo, f.getId(), f.getHorarioId(), f.getEquipoId(), nombre(equipo, f),
                            c.publicado() == null ? null : datos(c.publicado()), datos(f), c.cambiadoEnApp()));
        }

        List<CambiosDeEquipo> equipos = new ArrayList<>();

        porEquipo.forEach((equipoId, cambios) -> {
            EquipoDeHorario equipo = contexto.equipos().get(equipoId);
            equipos.add(new CambiosDeEquipo(equipoId, cambios.get(0).equipoNombre(),
                    equipo == null ? null : equipo.categoria(), cambios));
        });

        equipos.sort(Comparator.comparingInt(
                (CambiosDeEquipo e) -> contexto.posicion().getOrDefault(e.equipoId(), Integer.MAX_VALUE))
                .thenComparing(CambiosDeEquipo::equipoNombre, Comparator.nullsLast(Comparator.naturalOrder())));

        // Publicados después de empezar el borrador: no están en él y al cargar no se tocan
        Set<Long> enBorrador = new HashSet<>();
        filas.forEach(f -> {
            if (f.getHorarioId() != null) {
                enBorrador.add(f.getHorarioId());
            }
        });

        List<CambioHorario> creadosEnApp = new ArrayList<>();

        for (HorarioEntrenamiento h : contexto.publicados().values()) {

            if (!enBorrador.contains(h.getId())) {
                EquipoDeHorario equipo = contexto.equipos().get(h.getEquipoId());
                creadosEnApp.add(new CambioHorario(CambioHorario.CREADO_EN_APP, null, h.getId(), h.getEquipoId(),
                        equipo == null ? equipoGestionDao.obtenerNombreEquipo(h.getEquipoId()) : equipo.nombre(),
                        datos(h), null, false));
            }
        }

        return new ComparacionBorrador(activa.getId(), true, deOtraTemporada, nuevos, modificados, borrados, conflictos,
                equipos, creadosEnApp);
    }

    // ---- Cargar en la app ---------------------------------------------------------------------------------------------

    @Override
    public ResultadoCarga cargar(String usuarioPanel, boolean sustituirCambiadosEnApp) {

        exigirUsuario(usuarioPanel);

        return enTransaccion(() -> {

            TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

            if (activa == null) {
                throw new IllegalArgumentException("No hay ninguna temporada activa");
            }

            if (borradorDao.contarDeOtrasTemporadas(activa.getId()) > 0) {
                throw new IllegalArgumentException(MENSAJE_BORRADOR_OTRA_TEMPORADA);
            }

            List<HorarioBorrador> filas = borradorDao.obtenerPorTemporada(activa.getId());

            if (filas.isEmpty()) {
                throw new IllegalArgumentException("No hay ningún borrador que cargar.");
            }

            ComparacionBorrador comparacion = comparar();

            if (!comparacion.hayCambios()) {
                throw new IllegalArgumentException("El borrador no tiene cambios que cargar en la app.");
            }

            if (comparacion.hayConflictos() && !sustituirCambiadosEnApp) {
                throw new IllegalArgumentException("Hay horarios que se han cambiado en la app mientras tanto. Marca "
                        + "«Sustituir también los cambiados en la app» para cargarlos igualmente.");
            }

            List<Calculo> calculos = calcular(filas, contexto(activa.getId()).publicados());

            int creados = 0, cambiados = 0, quitados = 0;
            int actualizadas = 0, borradas = 0, canceladas = 0;
            Set<Long> equipos = new HashSet<>();

            for (Calculo c : calculos) {

                HorarioBorrador f = c.fila();
                HorarioOperacionResponse resultado;

                switch (c.estado()) {

                    case HorarioBorradorFila.NUEVO -> {
                        HorarioEntrenamientoCrearRequest crear = new HorarioEntrenamientoCrearRequest();

                        crear.setEquipoId(f.getEquipoId());
                        crear.setDiaSemana(f.getDiaSemana());
                        crear.setHora(f.getHora());
                        crear.setHoraFin(f.getHoraFin());
                        crear.setLugar(f.getLugar());
                        crear.setObservaciones(f.getObservaciones());
                        crear.setZona(f.getZona());

                        resultado = horarioService.crear(null, usuarioPanel, crear);

                        if (!f.isActivo()) {
                            // Se crea activo y se desactiva: retira las sesiones que acaba de generar
                            resultado = suma(resultado, horarioService.actualizar(null, usuarioPanel,
                                    resultado.horario().getId(), actualizar(f)));
                        }

                        creados++;
                    }

                    case HorarioBorradorFila.MODIFICADO -> {
                        resultado = horarioService.actualizar(null, usuarioPanel, f.getHorarioId(), actualizar(f));
                        cambiados++;
                    }

                    case HorarioBorradorFila.BORRADO -> {
                        resultado = horarioService.eliminar(null, usuarioPanel, f.getHorarioId());
                        quitados++;
                    }

                    default -> {
                        continue;
                    }
                }

                equipos.add(f.getEquipoId());
                actualizadas += resultado.resumen().sesionesActualizadas();
                borradas += resultado.resumen().sesionesBorradas();
                canceladas += resultado.resumen().sesionesCanceladas();
            }

            borradorDao.eliminarPorTemporada(activa.getId());

            return new ResultadoCarga(creados, cambiados, quitados, equipos.size(),
                    new ResumenHorario(actualizadas, borradas, canceladas));
        });
    }

    private HorarioEntrenamientoActualizarRequest actualizar(HorarioBorrador f) {

        HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();

        request.setDiaSemana(f.getDiaSemana());
        request.setHora(f.getHora());
        request.setHoraFin(f.getHoraFin());
        request.setLugar(f.getLugar());
        request.setObservaciones(f.getObservaciones());
        request.setZona(f.getZona());
        request.setActivo(f.isActivo());

        return request;
    }

    private HorarioOperacionResponse suma(HorarioOperacionResponse a, HorarioOperacionResponse b) {

        return new HorarioOperacionResponse(b.horario() != null ? b.horario() : a.horario(),
                new ResumenHorario(a.resumen().sesionesActualizadas() + b.resumen().sesionesActualizadas(),
                        a.resumen().sesionesBorradas() + b.resumen().sesionesBorradas(),
                        a.resumen().sesionesCanceladas() + b.resumen().sesionesCanceladas()));
    }

    // ---- Cálculo ------------------------------------------------------------------------------------------------------

    private record Calculo(HorarioBorrador fila, HorarioEntrenamiento publicado, String estado, boolean cambiadoEnApp) {
    }

    private record Contexto(Map<Long, HorarioEntrenamiento> publicados, Map<Long, EquipoDeHorario> equipos,
            List<EquipoDeHorario> listaEquipos, Map<Long, Integer> posicion) {
    }

    private Contexto contexto(Long temporadaId) {

        Map<Long, HorarioEntrenamiento> publicados = new LinkedHashMap<>();
        horarioDao.obtenerPorTemporada(temporadaId).forEach(h -> publicados.put(h.getId(), h));

        List<EquipoDeHorario> lista = horarioDao.obtenerEquiposDeTemporada(temporadaId);
        Map<Long, EquipoDeHorario> equipos = new HashMap<>();
        Map<Long, Integer> posicion = new HashMap<>();

        for (EquipoDeHorario e : lista) {
            equipos.put(e.id(), e);
            posicion.put(e.id(), posicion.size() + 1);
        }

        return new Contexto(publicados, equipos, lista, posicion);
    }

    /** Qué es cada fila del borrador frente a lo publicado. Las filas de un publicado que ya no existe se ignoran. */
    private List<Calculo> calcular(List<HorarioBorrador> filas, Map<Long, HorarioEntrenamiento> publicados) {

        List<Calculo> resultado = new ArrayList<>();

        for (HorarioBorrador f : filas) {

            if (f.getHorarioId() == null) {
                resultado.add(new Calculo(f, null, HorarioBorradorFila.NUEVO, false));
                continue;
            }

            HorarioEntrenamiento publicado = publicados.get(f.getHorarioId());

            if (publicado == null) {
                continue;
            }

            // Sin tocar en el panel: sigue a la app, nunca es un cambio del borrador ni un conflicto
            if (!f.isEditado()) {
                resultado.add(new Calculo(f, publicado, HorarioBorradorFila.SIN_CAMBIOS, false));
                continue;
            }

            boolean cambiadoEnApp = !mismaFecha(publicado.getFechaActualizacion(), f.getBaseFechaActualizacion());
            String estado;

            if (f.isBorrado()) {
                estado = HorarioBorradorFila.BORRADO;
            } else if (iguales(publicado, f)) {
                estado = HorarioBorradorFila.SIN_CAMBIOS;
            } else {
                estado = HorarioBorradorFila.MODIFICADO;
            }

            resultado.add(new Calculo(f, publicado, estado, cambiadoEnApp));
        }

        return resultado;
    }

    private boolean iguales(HorarioEntrenamiento publicado, HorarioBorrador f) {

        return publicado.getDiaSemana().equals(f.getDiaSemana())
                && HorasEntrenamiento.iguales(publicado.getHora(), f.getHora())
                && HorasEntrenamiento.iguales(publicado.getHoraFin(), f.getHoraFin())
                && HorasEntrenamiento.iguales(publicado.getLugar(), f.getLugar())
                && HorasEntrenamiento.iguales(publicado.getObservaciones(), f.getObservaciones())
                && HorasEntrenamiento.iguales(publicado.getZona(), f.getZona())
                && publicado.isActivo() == f.isActivo();
    }

    private static boolean mismaFecha(Timestamp a, Timestamp b) {

        if (a == null || b == null) {
            return a == null && b == null;
        }

        return a.compareTo(b) == 0;
    }

    private static DatosHorario datos(HorarioEntrenamiento h) {
        return new DatosHorario(h.getDiaSemana(), h.getHora(), h.getHoraFin(), h.getLugar(), h.isActivo(), h.getObservaciones(),
                h.getZona());
    }

    private static DatosHorario datos(HorarioBorrador f) {
        return new DatosHorario(f.getDiaSemana(), f.getHora(), f.getHoraFin(), f.getLugar(), f.isActivo(), f.getObservaciones(),
                f.getZona());
    }

    private String nombre(EquipoDeHorario equipo, HorarioBorrador fila) {
        return equipo != null ? equipo.nombre() : equipoGestionDao.obtenerNombreEquipo(fila.getEquipoId());
    }

    private static List<HorarioBorradorFila> publicados(CuadranteClubResponse cuadrante) {

        List<HorarioBorradorFila> filas = new ArrayList<>();

        for (HorarioClubResponse h : cuadrante.horarios()) {
            filas.add(new HorarioBorradorFila(null, h.id(), h.equipoId(), h.equipoNombre(), h.categoria(),
                    h.ordenEquipo(), h.diaSemana(), h.hora(), h.horaFin(), h.lugar(), h.observaciones(), h.zona(), h.activo(),
                    HorarioBorradorFila.SIN_CAMBIOS, false, null));
        }

        return filas;
    }

    // ---- Utilidades ------------------------------------------------------------------------------------------------

    private <T> T enTransaccion(Supplier<T> accion) {
        return new TransactionTemplate(transactionManager).execute(estado -> accion.get());
    }

    private Timestamp ahora() {
        return Timestamp.valueOf(LocalDateTime.now(clock));
    }

    private void exigirUsuario(String usuarioPanel) {

        if (usuarioPanel == null || usuarioPanel.isBlank()) {
            throw new SecurityException("Usuario no válido");
        }
    }

    /** El borrador es solo de la temporada activa: con otra, el mismo aviso que el resto de cambios de horarios. */
    private TemporadaDTO exigirActiva(Long temporadaId) {

        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();

        if (activa == null) {
            throw new IllegalArgumentException("No hay ninguna temporada activa");
        }

        if (temporadaId == null || !activa.getId().equals(temporadaId)) {
            throw new IllegalArgumentException(HorarioEntrenamientoServiceImpl.MENSAJE_SOLO_TEMPORADA_ACTIVA);
        }

        return activa;
    }

    private static String limpiar(String valor) {

        if (valor == null) {
            return null;
        }

        String resultado = valor.trim();

        return resultado.isEmpty() ? null : resultado;
    }
}
