package com.mikedev.mutxamelcf.mvc.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.model.PeriodoFestivoResponse;
import com.mikedev.mutxamelcf.model.ResumenFestivo;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/**
 * Periodos festivos (Navidad, Semana Santa…): en esas fechas el horario semanal no genera entrenamientos. Solo SUPER y
 * ADMIN (ver SecurityConfig). Los periodos se guardan con el usuario del panel (CREADO_POR_PANEL).
 */
@Controller
@RequestMapping("/admin/festivos")
public class FestivosAdminController {

    private static final Logger logger = LoggerFactory.getLogger(FestivosAdminController.class);

    private final PeriodoFestivoService periodoFestivoService;
    private final TemporadaService temporadaService;

    public FestivosAdminController(PeriodoFestivoService periodoFestivoService, TemporadaService temporadaService) {
        this.periodoFestivoService = periodoFestivoService;
        this.temporadaService = temporadaService;
    }

    @GetMapping
    public String listar(@RequestParam(required = false) Long temporadaId,
            @RequestParam(required = false) Long editar, @RequestParam(required = false) String copiar, Model model) {

        List<TemporadaDTO> temporadas = temporadaService.obtenerTodos();
        TemporadaDTO seleccionada = temporadaId != null ? temporadaService.obtenerPorId(temporadaId)
                : temporadaService.obtenerTemporadaActiva();

        if (seleccionada == null && !temporadas.isEmpty()) {
            seleccionada = temporadas.get(0);
        }

        model.addAttribute("temporadas", temporadas);
        model.addAttribute("temporadaSeleccionada", seleccionada);
        model.addAttribute("categorias", periodoFestivoService.categorias());
        model.addAttribute("temas", TemaArranque.values());
        model.addAttribute("temaHoy", periodoFestivoService.temaActivoHoy());

        List<PeriodoFestivoResponse> periodos = seleccionada == null ? List.of()
                : periodoFestivoService.listar(seleccionada.getId());

        model.addAttribute("periodos", periodos);

        // El periodo que se edita, o uno vacío para crear
        PeriodoFestivoResponse formulario = periodos.stream().filter(p -> p.id().equals(editar)).findFirst().orElse(null);

        model.addAttribute("formulario", formulario);

        // "Copiar de la temporada anterior": solo una propuesta para revisar; no se guarda nada
        if (copiar != null && seleccionada != null) {
            model.addAttribute("propuesta", periodoFestivoService.proponerDeTemporadaAnterior(seleccionada.getId()));
            model.addAttribute("copiando", true);
        }

        return "admin/festivos";
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long id, @RequestParam Long temporadaId,
            @RequestParam String nombre,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
            @RequestParam(required = false) String todoElClub,
            @RequestParam(required = false) String temaArranque, @RequestParam(required = false) String soloTema,
            @RequestParam(name = "categorias", required = false) List<String> categorias,
            Authentication authentication, RedirectAttributes redirect) {

        PeriodoFestivoRequest request = new PeriodoFestivoRequest();

        request.setNombre(nombre);
        request.setFechaInicio(fechaInicio);
        request.setFechaFin(fechaFin);
        request.setTodoElClub(todoElClub != null);
        request.setCategorias(categorias == null ? new ArrayList<>() : categorias);
        // Desde el panel siempre vienen los dos campos (vacío = sin tema)
        request.setTemaArranque(temaArranque);
        request.setSoloTema(soloTema != null);
        request.setTemporadaId(temporadaId);

        try {

            PeriodoFestivoOperacionResponse resultado = id == null
                    ? periodoFestivoService.crear(null, authentication.getName(), request)
                    : periodoFestivoService.actualizar(null, authentication.getName(), id, request);

            redirect.addFlashAttribute("mensaje",
                    (id == null ? "Periodo creado. " : "Periodo guardado. ") + textoResumen(resultado.resumen()));

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al guardar el periodo festivo: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido guardar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/festivos?temporadaId=" + temporadaId;
    }

    @PostMapping("/borrar")
    public String borrar(@RequestParam Long id, @RequestParam Long temporadaId, Authentication authentication,
            RedirectAttributes redirect) {

        try {

            PeriodoFestivoOperacionResponse resultado = periodoFestivoService.eliminar(null, authentication.getName(), id);

            redirect.addFlashAttribute("mensaje", "Periodo eliminado. " + textoResumen(resultado.resumen()));

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al borrar el periodo festivo: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido borrar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/festivos?temporadaId=" + temporadaId;
    }

    /** "Se han quitado 34 entrenamientos (2 cancelados porque tenían actividad). Se ha avisado a 5 equipos." */
    static String textoResumen(ResumenFestivo r) {

        List<String> frases = new ArrayList<>();

        int quitados = r.sesionesBorradas() + r.sesionesCanceladas();

        if (quitados > 0) {
            frases.add("Se han quitado " + quitados + (quitados == 1 ? " entrenamiento" : " entrenamientos")
                    + (r.sesionesCanceladas() > 0
                            ? " (" + r.sesionesCanceladas() + (r.sesionesCanceladas() == 1 ? " cancelado" : " cancelados")
                                    + " porque tenían actividad)"
                            : "")
                    + ".");
        }

        if (r.sesionesRegeneradas() > 0) {
            frases.add("Se han vuelto a generar " + r.sesionesRegeneradas()
                    + (r.sesionesRegeneradas() == 1 ? " entrenamiento." : " entrenamientos."));
        }

        if (r.equiposAvisados() > 0) {
            frases.add("Se ha avisado a " + r.equiposAvisados() + (r.equiposAvisados() == 1 ? " equipo." : " equipos."));
        }

        return frases.isEmpty() ? "No ha cambiado ningún entrenamiento." : String.join(" ", frases);
    }
}
