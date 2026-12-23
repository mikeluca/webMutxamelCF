package com.mikedev.mutxamelcf.mvc.controller;

import java.time.LocalDate;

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

import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemasAppResponse;
import com.mikedev.mutxamelcf.service.TemaAppService;

/**
 * Temas de la pantalla de arranque de la app (Administración General → Temas). Solo SUPER (ver PermisosPanel). Se
 * guardan con el usuario del panel (CREADO_POR_PANEL).
 */
@Controller
@RequestMapping("/admin/temas")
public class TemasAdminController {

    private static final Logger logger = LoggerFactory.getLogger(TemasAdminController.class);

    private final TemaAppService temaAppService;

    public TemasAdminController(TemaAppService temaAppService) {
        this.temaAppService = temaAppService;
    }

    @GetMapping
    public String listar(@RequestParam(required = false) Long editar, Model model) {

        TemasAppResponse respuesta = temaAppService.listar();

        model.addAttribute("temas", respuesta.temas());
        model.addAttribute("temaHoy", respuesta.activoHoy());
        model.addAttribute("opciones", TemaArranque.values());
        model.addAttribute("formulario",
                respuesta.temas().stream().filter(t -> t.id().equals(editar)).findFirst().orElse(null));

        return "admin/temas";
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long id, @RequestParam String nombre,
            @RequestParam(required = false) String tema,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
            Authentication authentication, RedirectAttributes redirect) {

        TemaAppRequest request = new TemaAppRequest();

        request.setNombre(nombre);
        request.setTema(tema);
        request.setFechaInicio(fechaInicio);
        request.setFechaFin(fechaFin);

        try {

            TemaAppResponse guardado = id == null ? temaAppService.crear(null, authentication.getName(), request)
                    : temaAppService.actualizar(null, authentication.getName(), id, request);

            redirect.addFlashAttribute("mensaje", (id == null ? "Tema creado." : "Tema guardado.")
                    + (guardado.oculto() ? " Atención: otro tema lo tapa todos sus días y no se verá." : ""));

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al guardar el tema: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido guardar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/temas";
    }

    @PostMapping("/borrar")
    public String borrar(@RequestParam Long id, Authentication authentication, RedirectAttributes redirect) {

        try {

            temaAppService.eliminar(null, authentication.getName(), id);
            redirect.addFlashAttribute("mensaje", "Tema eliminado.");

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al borrar el tema: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido borrar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/temas";
    }
}
