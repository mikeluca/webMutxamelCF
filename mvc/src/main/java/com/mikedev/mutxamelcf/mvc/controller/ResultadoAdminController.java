package com.mikedev.mutxamelcf.mvc.controller;

import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.mikedev.mutxamelcf.model.EquipoDTO;
import com.mikedev.mutxamelcf.model.PartidoDTO;
import com.mikedev.mutxamelcf.model.PartidoGuardarRequest;
import com.mikedev.mutxamelcf.service.EquipoService;
import com.mikedev.mutxamelcf.service.PartidoService;

@Controller
@RequestMapping("/admin")
public class ResultadoAdminController {

	private static final Logger logger = LoggerFactory.getLogger(ResultadoAdminController.class);

	private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private static final String DEPORTE_FUTBOL_SALA = "FS";

	private final PartidoService partidoService;

	private final EquipoService equiposService;

	public ResultadoAdminController(PartidoService partidoService, EquipoService equiposService) {
		this.partidoService = partidoService;
		this.equiposService = equiposService;
	}

	// Método para listar el calendario/resultados: un acordeón por equipo,
	// con todos sus partidos (histórico + futuros).
	@GetMapping("/calendario-resultados")
	public String listarResultados(Model model) {
		logger.debug("Inicio listarResultados");

		List<EquipoDTO> listaEquipos = equiposService.obtenerTodos();
		model.addAttribute("listaEquipos", listaEquipos);

		List<EquipoConPartidos> equiposFutbol = new ArrayList<>();
		List<EquipoConPartidos> equiposFutbolSala = new ArrayList<>();

		for (EquipoDTO equipo : listaEquipos) {

			List<PartidoDTO> partidos = partidoService.obtenerPorEquipo(equipo.getId());

			EquipoConPartidos equipoConPartidos = new EquipoConPartidos(equipo, partidos);

			if (DEPORTE_FUTBOL_SALA.equals(equipo.getDeporte())) {
				equiposFutbolSala.add(equipoConPartidos);
			} else {
				equiposFutbol.add(equipoConPartidos);
			}
		}

		List<String> categorias = equiposService.obtenerCategorias();
		model.addAttribute("categorias", categorias);
		model.addAttribute("equiposFutbol", equiposFutbol);
		model.addAttribute("equiposFutbolSala", equiposFutbolSala);


		logger.debug("Fin listarResultados: equiposFutbol={}, equiposFutbolSala={}", equiposFutbol.size(),
				equiposFutbolSala.size());

		return "admin/calendario-resultados";
	}

	// Método para crear un partido nuevo para un equipo.
	@PostMapping("/calendario-resultados/crear")
	public String crear(@RequestParam Long equipoId, @RequestParam String rival,
			@RequestParam(required = false) String dia, @RequestParam(required = false) String hora,
			@RequestParam(required = false) String campo, @RequestParam(required = false) String resultado,
			@RequestParam(required = false) String tipo) {

		logger.debug("Inicio crear: equipoId={}, rival={}", equipoId, rival);

		try {
			PartidoGuardarRequest request = construirRequest(equipoId, rival, dia, hora, campo, resultado, tipo);
			partidoService.crearComoAdmin(request);
		} catch (FechaInvalidaException e) {
			logger.error("Error al parsear la fecha del partido: {}", e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Fecha inválida";
		} catch (Exception e) {
			logger.error("Error al crear el partido: {}", e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Error al crear el partido";
		}

		logger.debug("Fin crear: equipoId={}", equipoId);
		return "redirect:/admin/calendario-resultados";
	}

	// Método para actualizar un partido existente.
	@PostMapping("/calendario-resultados/{id}/actualizar")
	public String actualizar(@PathVariable Long id, @RequestParam Long equipoId, @RequestParam String rival,
			@RequestParam(required = false) String dia, @RequestParam(required = false) String hora,
			@RequestParam(required = false) String campo, @RequestParam(required = false) String resultado,
			@RequestParam(required = false) String tipo) {

		logger.debug("Inicio actualizar: id={}, equipoId={}", id, equipoId);

		try {
			PartidoGuardarRequest request = construirRequest(equipoId, rival, dia, hora, campo, resultado, tipo);
			partidoService.actualizarComoAdmin(id, request);
		} catch (FechaInvalidaException e) {
			logger.error("Error al parsear la fecha del partido: {}", e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Fecha inválida";
		} catch (Exception e) {
			logger.error("Error al actualizar el partido: {}", e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Error al actualizar el partido";
		}

		logger.debug("Fin actualizar: id={}", id);
		return "redirect:/admin/calendario-resultados";
	}

	// Suspender: el partido se jugara otro dia. Motivo opcional y casilla "Avisar al equipo" (sin marcar por defecto).
	@PostMapping("/calendario-resultados/{id}/suspender")
	public String suspender(@PathVariable Long id, @RequestParam(required = false) String motivo,
			@RequestParam(required = false, defaultValue = "false") boolean avisar) {

		try {
			partidoService.suspenderComoAdmin(id, motivo, avisar);
		} catch (IllegalArgumentException e) {
			return "redirect:/admin/calendario-resultados?error=" + org.springframework.web.util.UriUtils
					.encodeQueryParam(e.getMessage(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception e) {
			logger.error("Error al suspender el partido {}: {}", id, e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Error al suspender el partido";
		}

		return "redirect:/admin/calendario-resultados";
	}

	// Quitar la suspension a mano.
	@PostMapping("/calendario-resultados/{id}/quitar-suspension")
	public String quitarSuspension(@PathVariable Long id) {

		try {
			partidoService.quitarSuspensionComoAdmin(id);
		} catch (IllegalArgumentException e) {
			return "redirect:/admin/calendario-resultados?error=" + org.springframework.web.util.UriUtils
					.encodeQueryParam(e.getMessage(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception e) {
			logger.error("Error al quitar la suspension del partido {}: {}", id, e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Error al quitar la suspension del partido";
		}

		return "redirect:/admin/calendario-resultados";
	}

	// Lo que se borraría junto con el partido, para el diálogo de confirmación (JSON, lo pide el JS de la página).
	@GetMapping("/calendario-resultados/{id}/resumen-borrado")
	@ResponseBody
	public ResponseEntity<?> resumenBorrado(@PathVariable Long id) {

		try {
			return ResponseEntity.ok(partidoService.resumenBorradoComoAdmin(id));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
		} catch (Exception e) {
			logger.error("Error al consultar lo que se borraría del partido {}: {}", id, e.getMessage(), e);
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
					.body("Error al consultar lo que se borraría del partido");
		}
	}

	// Método para eliminar un partido existente, con todos sus datos.
	@PostMapping("/calendario-resultados/{id}/eliminar")
	public String eliminar(@PathVariable Long id, Principal principal) {

		logger.debug("Inicio eliminar: id={}", id);

		try {
			partidoService.eliminarComoAdmin(id, principal != null ? principal.getName() : null);
		} catch (Exception e) {
			logger.error("Error al eliminar el partido: {}", e.getMessage(), e);
			return "redirect:/admin/calendario-resultados?error=Error al eliminar el partido";
		}

		logger.debug("Fin eliminar: id={}", id);
		return "redirect:/admin/calendario-resultados";
	}

	private PartidoGuardarRequest construirRequest(Long equipoId, String rival, String dia, String hora,
			String campo, String resultado, String tipo) {

		LocalDate fecha = null;

		if (dia != null && !dia.isBlank()) {
			try {
				fecha = LocalDate.parse(dia, FORMATO_FECHA);
			} catch (DateTimeParseException e) {
				throw new FechaInvalidaException(e);
			}
		}

		return new PartidoGuardarRequest(equipoId, rival, fecha, hora, campo, resultado, tipo);
	}

	private static final class FechaInvalidaException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		FechaInvalidaException(Throwable causa) {
			super("Fecha inválida", causa);
		}
	}
}
