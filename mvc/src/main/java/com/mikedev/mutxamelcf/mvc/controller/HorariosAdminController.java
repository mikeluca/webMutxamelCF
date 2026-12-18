package com.mikedev.mutxamelcf.mvc.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mikedev.mutxamelcf.model.ComparacionBorrador;
import com.mikedev.mutxamelcf.model.CuadranteBorradorResponse;
import com.mikedev.mutxamelcf.model.HorarioBorradorFila;
import com.mikedev.mutxamelcf.model.PartidosCasaResponse;
import com.mikedev.mutxamelcf.model.ResultadoCarga;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioBorradorService;
import com.mikedev.mutxamelcf.service.PartidosCasaService;
import com.mikedev.mutxamelcf.service.TemporadaService;
import com.mikedev.mutxamelcf.serviceimpl.FinDeSemana;

/**
 * Horarios de entrenamiento de todo el club (cuadrante semanal). Solo SUPER y ADMIN (ver PermisosPanel).
 *
 * Los cambios del panel se guardan en un <b>borrador</b> (HORARIOS_BORRADOR) que no llega a la app: ni entrenamientos
 * ni calendario ni avisos. «Cargar en la app» lo aplica a los horarios publicados con la misma lógica que la app.
 */
@Controller
@RequestMapping("/admin/horarios")
public class HorariosAdminController {

    private static final Logger logger = LoggerFactory.getLogger(HorariosAdminController.class);

    static final String MENSAJE_GUARDADO = "Guardado en el borrador. No llega a la app hasta que pulses Cargar en la app.";

    private final HorarioBorradorService borradorService;
    private final TemporadaService temporadaService;
    private final PartidosCasaService partidosCasaService;
    private final ObjectMapper objectMapper;

    public HorariosAdminController(HorarioBorradorService borradorService, TemporadaService temporadaService,
            PartidosCasaService partidosCasaService, ObjectMapper objectMapper) {
        this.borradorService = borradorService;
        this.temporadaService = temporadaService;
        this.partidosCasaService = partidosCasaService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public String ver(@RequestParam(required = false) Long temporadaId, @RequestParam(required = false) String fs,
            Model model) throws JsonProcessingException {

        List<TemporadaDTO> temporadas = temporadaService.obtenerTodos();
        TemporadaDTO seleccionada = temporadaId != null ? temporadaService.obtenerPorId(temporadaId)
                : temporadaService.obtenerTemporadaActiva();

        if (seleccionada == null && !temporadas.isEmpty()) {
            seleccionada = temporadas.get(0);
        }

        model.addAttribute("temporadas", temporadas);
        model.addAttribute("temporadaSeleccionada", seleccionada);

        CuadranteBorradorResponse cuadrante = borradorService.cuadrante(seleccionada != null ? seleccionada.getId() : null);

        // Solo se cambian los horarios de la temporada activa; las demás se consultan
        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();
        boolean esActiva = seleccionada != null && activa != null && activa.getId().equals(seleccionada.getId());

        // Se enseñan los inactivos de entrada si la temporada no tiene ninguno activo y sí alguno inactivo (los copiados
        // al cerrar la temporada anterior)
        boolean hayActivos = cuadrante.horarios().stream().anyMatch(HorarioBorradorFila::activo);
        boolean hayInactivos = cuadrante.horarios().stream().anyMatch(h -> !h.activo());

        // Horarios antiguos fuera de la franja del horario semanal (15:00-23:00): se siguen viendo, con un aviso
        model.addAttribute("hayFueraDeFranja", cuadrante.horarios().stream().anyMatch(HorariosAdminController::fueraDeFranja));
        model.addAttribute("soloLectura", !esActiva);
        model.addAttribute("mostrarInactivosPorDefecto", !hayActivos && hayInactivos);
        model.addAttribute("hayBorrador", esActiva && cuadrante.hayBorrador());
        model.addAttribute("borradorDeOtraTemporada", esActiva && cuadrante.borradorDeOtraTemporada());
        model.addAttribute("cambiosBorrador", cuadrante.cambios());
        model.addAttribute("ultimoUsuario", cuadrante.ultimoUsuario());
        model.addAttribute("ultimoCambio", cuadrante.ultimoCambio());
        model.addAttribute("cuadranteJson", objectMapper.writeValueAsString(cuadrante));

        // El bloque Entrenamientos es de lunes a viernes: los horarios activos de sábado o domingo no se pintan, se avisa
        List<HorarioBorradorFila> enFinDeSemana = cuadrante.horarios().stream()
                .filter(h -> h.activo() && h.diaSemana() >= 6).toList();
        model.addAttribute("horariosFinDeSemana", enFinDeSemana.size());
        model.addAttribute("equiposHorariosFinDeSemana", enFinDeSemana.stream().map(HorarioBorradorFila::equipoNombre)
                .distinct().collect(Collectors.joining(", ")));

        // Bloque Partidos en casa: el fin de semana elegido (?fs=, el viernes) o el de hoy; es independiente de la temporada
        PartidosCasaResponse partidos = partidosEnCasa(parsearFecha(fs), model);
        LocalDate viernes = LocalDate.parse(partidos.viernes());
        model.addAttribute("partidosJson", objectMapper.writeValueAsString(partidos));
        model.addAttribute("fsViernes", partidos.viernes());
        model.addAttribute("fsAnterior", viernes.minusWeeks(1).toString());
        model.addAttribute("fsSiguiente", viernes.plusWeeks(1).toString());

        return "admin/horarios";
    }

    private PartidosCasaResponse partidosEnCasa(LocalDate fecha, Model model) {

        try {

            return partidosCasaService.partidosEnCasa(fecha);

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al leer los partidos en casa del fin de semana: {}", e.getMessage(), e);
            model.addAttribute("errorPartidos",
                    "No se han podido cargar los partidos en casa: error de base de datos. Revisa los registros del servidor.");

            LocalDate viernes = FinDeSemana.viernes(fecha != null ? fecha : LocalDate.now());

            return new PartidosCasaResponse(viernes.toString(), viernes.plusDays(1).toString(),
                    viernes.plusDays(2).toString(), FinDeSemana.lunes(viernes).toString(), List.of());
        }
    }

    /** La fecha de ?fs=yyyy-MM-dd, o null si no viene o no es una fecha (entonces vale el fin de semana de hoy). */
    static LocalDate parsearFecha(String texto) {

        if (texto == null || texto.isBlank()) {
            return null;
        }

        try {
            return LocalDate.parse(texto.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long borradorId, @RequestParam(required = false) Long horarioId,
            @RequestParam Long temporadaId, @RequestParam(required = false) Long equipoId, @RequestParam Integer diaSemana,
            @RequestParam String hora, @RequestParam(required = false) String horaFin,
            @RequestParam(required = false) String lugar, @RequestParam(required = false) String observaciones, @RequestParam(required = false) String zona,
            @RequestParam(required = false) String activo,
            Authentication authentication, RedirectAttributes redirect) {

        try {

            borradorService.guardar(authentication.getName(), temporadaId, borradorId, horarioId, equipoId, diaSemana,
                    hora, horaFin, lugar, observaciones, zona, activo != null);

            redirect.addFlashAttribute("mensaje", MENSAJE_GUARDADO);

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al guardar el horario en el borrador: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido guardar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios?temporadaId=" + temporadaId;
    }

    @PostMapping("/borrar")
    public String borrar(@RequestParam(required = false) Long borradorId, @RequestParam(required = false) Long horarioId,
            @RequestParam Long temporadaId, Authentication authentication, RedirectAttributes redirect) {

        try {

            borradorService.borrar(authentication.getName(), temporadaId, borradorId, horarioId);

            redirect.addFlashAttribute("mensaje", "Borrado en el borrador. No llega a la app hasta que pulses Cargar en la app.");

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al borrar el horario del borrador: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido borrar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios?temporadaId=" + temporadaId;
    }

    @PostMapping("/recuperar")
    public String recuperar(@RequestParam Long borradorId, @RequestParam Long temporadaId, Authentication authentication,
            RedirectAttributes redirect) {

        try {

            borradorService.recuperar(authentication.getName(), temporadaId, borradorId);

            redirect.addFlashAttribute("mensaje", "Horario recuperado en el borrador.");

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al recuperar el horario del borrador: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido recuperar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios?temporadaId=" + temporadaId;
    }

    // ---- Cargar en la app ----------------------------------------------------------------------------------------

    /** La vista previa: lo que haría «Cargar en la app». */
    @GetMapping("/cargar")
    public String vistaPrevia(Model model) {

        ComparacionBorrador comparacion = borradorService.comparar();

        model.addAttribute("comparacion", comparacion);

        return "admin/horariosCargar";
    }

    @PostMapping("/cargar")
    public String cargar(@RequestParam(required = false) String sustituir, Authentication authentication,
            RedirectAttributes redirect) {

        try {

            ResultadoCarga r = borradorService.cargar(authentication.getName(), sustituir != null);

            redirect.addFlashAttribute("mensaje", textoCarga(r));

            return "redirect:/admin/horarios";

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al cargar el borrador de horarios: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha cargado nada: error de base de datos. Revisa los registros del servidor. "
                            + "El borrador se queda como estaba.");
        }

        return "redirect:/admin/horarios/cargar";
    }

    @PostMapping("/descartar")
    public String descartar(Authentication authentication, RedirectAttributes redirect) {

        try {

            borradorService.descartar(authentication.getName());

            redirect.addFlashAttribute("mensaje", "Borrador descartado. Los horarios de la app no han cambiado.");

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al descartar el borrador de horarios: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido descartar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios";
    }

    /** Inicio antes de las 15:00 o a las 23:00 o más tarde, o fin después de las 23:00. */
    static boolean fueraDeFranja(HorarioBorradorFila h) {

        int inicio = minutos(h.hora());
        int fin = minutos(h.horaFin());

        return inicio >= 0 && (inicio < 15 * 60 || inicio >= 23 * 60) || fin > 23 * 60;
    }

    private static int minutos(String hora) {

        if (hora == null || !hora.matches("\\d{1,2}:\\d{2}.*")) {
            return -1;
        }

        String[] partes = hora.split(":");

        return Integer.parseInt(partes[0]) * 60 + Integer.parseInt(partes[1].substring(0, 2));
    }

    /** "Horarios cargados en la app: 2 creados, 3 cambiados, 1 quitados. Entrenamientos actualizados: ..." */
    static String textoCarga(ResultadoCarga r) {

        return "Horarios cargados en la app: " + r.creados() + " creados, " + r.cambiados() + " cambiados, "
                + r.quitados() + " quitados. Entrenamientos actualizados: " + r.resumen().sesionesActualizadas()
                + ", borrados: " + r.resumen().sesionesBorradas() + ", cancelados: " + r.resumen().sesionesCanceladas()
                + ". Los equipos recibirán el aviso en unos minutos.";
    }
}
