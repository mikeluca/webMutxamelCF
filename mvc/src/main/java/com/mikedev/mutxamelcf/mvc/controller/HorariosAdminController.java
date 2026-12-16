package com.mikedev.mutxamelcf.mvc.controller;

import java.util.List;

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
import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.model.HorarioClubResponse;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioOperacionResponse;
import com.mikedev.mutxamelcf.model.ResumenHorario;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/**
 * Horarios de entrenamiento de todo el club (cuadrante semanal). Solo SUPER y ADMIN (ver PermisosPanel). Usa la misma
 * lógica que la app; el usuario del panel queda en el log y USUARIO_ACTUALIZO_ID se queda a NULL.
 */
@Controller
@RequestMapping("/admin/horarios")
public class HorariosAdminController {

    private static final Logger logger = LoggerFactory.getLogger(HorariosAdminController.class);

    private final HorarioEntrenamientoService horarioService;
    private final TemporadaService temporadaService;
    private final ObjectMapper objectMapper;

    public HorariosAdminController(HorarioEntrenamientoService horarioService, TemporadaService temporadaService,
            ObjectMapper objectMapper) {
        this.horarioService = horarioService;
        this.temporadaService = temporadaService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public String ver(@RequestParam(required = false) Long temporadaId, Model model) throws JsonProcessingException {

        List<TemporadaDTO> temporadas = temporadaService.obtenerTodos();
        TemporadaDTO seleccionada = temporadaId != null ? temporadaService.obtenerPorId(temporadaId)
                : temporadaService.obtenerTemporadaActiva();

        if (seleccionada == null && !temporadas.isEmpty()) {
            seleccionada = temporadas.get(0);
        }

        model.addAttribute("temporadas", temporadas);
        model.addAttribute("temporadaSeleccionada", seleccionada);

        CuadranteClubResponse cuadrante = horarioService.cuadranteClub(seleccionada != null ? seleccionada.getId() : null);

        // Solo se cambian los horarios de la temporada activa; las demás se consultan
        TemporadaDTO activa = temporadaService.obtenerTemporadaActiva();
        boolean esActiva = seleccionada != null && activa != null && activa.getId().equals(seleccionada.getId());

        // Se enseñan los inactivos de entrada si la temporada no tiene ninguno activo y sí alguno inactivo (los copiados
        // al cerrar la temporada anterior)
        boolean hayActivos = cuadrante.horarios().stream().anyMatch(HorarioClubResponse::activo);
        boolean hayInactivos = cuadrante.horarios().stream().anyMatch(h -> !h.activo());

        model.addAttribute("soloLectura", !esActiva);
        model.addAttribute("mostrarInactivosPorDefecto", !hayActivos && hayInactivos);
        model.addAttribute("cuadranteJson", objectMapper.writeValueAsString(cuadrante));

        return "admin/horarios";
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long id, @RequestParam Long temporadaId,
            @RequestParam(required = false) Long equipoId, @RequestParam Integer diaSemana, @RequestParam String hora,
            @RequestParam(required = false) String horaFin, @RequestParam(required = false) String lugar,
            @RequestParam(required = false) String activo, Authentication authentication,
            RedirectAttributes redirect) {

        String fin = horaFin == null || horaFin.isBlank() ? null : horaFin.trim();
        String sitio = lugar == null || lugar.isBlank() ? null : lugar.trim();

        try {

            HorarioOperacionResponse resultado;

            if (id == null) {

                HorarioEntrenamientoCrearRequest request = new HorarioEntrenamientoCrearRequest();

                request.setEquipoId(equipoId);
                request.setDiaSemana(diaSemana);
                request.setHora(hora);
                request.setHoraFin(fin);
                request.setLugar(sitio);

                resultado = horarioService.crear(null, authentication.getName(), request);

            } else {

                HorarioEntrenamientoActualizarRequest request = new HorarioEntrenamientoActualizarRequest();

                request.setDiaSemana(diaSemana);
                request.setHora(hora);
                request.setHoraFin(fin);
                request.setLugar(sitio);
                request.setActivo(activo != null);

                resultado = horarioService.actualizar(null, authentication.getName(), id, request);
            }

            redirect.addFlashAttribute("mensaje", "Horario guardado. " + textoResumen(resultado.resumen()));

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al guardar el horario: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido guardar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios?temporadaId=" + temporadaId;
    }

    @PostMapping("/borrar")
    public String borrar(@RequestParam Long id, @RequestParam Long temporadaId, Authentication authentication,
            RedirectAttributes redirect) {

        try {

            HorarioOperacionResponse resultado = horarioService.eliminar(null, authentication.getName(), id);

            redirect.addFlashAttribute("mensaje", "Horario borrado. " + textoResumen(resultado.resumen()));

        } catch (IllegalArgumentException e) {

            redirect.addFlashAttribute("error", e.getMessage());

        } catch (DataAccessException e) {

            logger.error("Error de base de datos al borrar el horario: {}", e.getMessage(), e);
            redirect.addFlashAttribute("error",
                    "No se ha podido borrar: error de base de datos. Revisa los registros del servidor.");
        }

        return "redirect:/admin/horarios?temporadaId=" + temporadaId;
    }

    /** "Sesiones actualizadas: 3, borradas: 1, canceladas: 0. El equipo recibirá el aviso en unos minutos." */
    static String textoResumen(ResumenHorario r) {

        return "Sesiones actualizadas: " + r.sesionesActualizadas() + ", borradas: " + r.sesionesBorradas()
                + ", canceladas: " + r.sesionesCanceladas() + ". El equipo recibirá el aviso en unos minutos.";
    }
}
