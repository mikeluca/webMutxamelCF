package com.mikedev.mutxamelcf.mvc.controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.mikedev.mutxamelcf.mvc.communication.ComunicacionesService;
import com.mikedev.mutxamelcf.mvc.communication.PedidoTiendaHelper;
import com.mikedev.mutxamelcf.mvc.config.PublicFormRateLimiter;
import com.mikedev.mutxamelcf.model.CuerpoTecnicoDTO;
import com.mikedev.mutxamelcf.model.EquipoDTO;
import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO.JugadorFila;
import com.mikedev.mutxamelcf.model.JugadorDTO;
import com.mikedev.mutxamelcf.model.NoticiaDTO;
import com.mikedev.mutxamelcf.model.ResultadoDTO;
import com.mikedev.mutxamelcf.service.CuerpoTecnicoService;
import com.mikedev.mutxamelcf.service.EquipoService;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;
import com.mikedev.mutxamelcf.service.JugadorService;
import com.mikedev.mutxamelcf.service.NoticiaService;
import com.mikedev.mutxamelcf.service.PartidoService;

import jakarta.servlet.http.HttpServletRequest;

@Controller
public class MainController {

	private static final Logger logger = LoggerFactory.getLogger(MainController.class);

	/** SEC-08: longitud máxima del mensaje del formulario de contacto. */
	private static final int LONGITUD_MAXIMA_MENSAJE_CONTACTO = 5000;

	private final ComunicacionesService comunicacionesService;

	private final JugadorService jugadoresService;

	private final CuerpoTecnicoService cuerpoTecnicoService;

	private final NoticiaService noticiaService;

	private final PartidoService partidoService;

	private final EquipoService equipoService;

	private final EstadisticasPublicasService estadisticasPublicasService;

	private final PublicFormRateLimiter formRateLimiter;

	public MainController(ComunicacionesService comunicacionesService, JugadorService jugadoresService,
			CuerpoTecnicoService cuerpoTecnicoService, NoticiaService noticiaService,
			PartidoService partidoService, EquipoService equipoService,
			EstadisticasPublicasService estadisticasPublicasService, PublicFormRateLimiter formRateLimiter) {
		this.comunicacionesService = comunicacionesService;
		this.jugadoresService = jugadoresService;
		this.cuerpoTecnicoService = cuerpoTecnicoService;
		this.noticiaService = noticiaService;
		this.partidoService = partidoService;
		this.equipoService = equipoService;
		this.estadisticasPublicasService = estadisticasPublicasService;
		this.formRateLimiter = formRateLimiter;
	}


	@GetMapping("/login")
	public String login(@RequestParam(required = false) String error, Model model) {
		logger.debug("Inicio login: error={}", error);
		if ("bloqueado".equals(error)) {
			model.addAttribute("errorMessage", "Demasiados intentos fallidos. Inténtalo de nuevo en unos minutos.");
		} else if (error != null) {
			model.addAttribute("errorMessage", "Usuario o contraseña incorrectos");
		}
		logger.debug("Fin login");
		return "login";
	}

	@GetMapping("/")
	public String pantallaCarga() {
		logger.debug("Inicio pantallaCarga");
		// Sirve la pantalla splash como la primera vista
		logger.debug("Fin pantallaCarga");
		return "pantalla-carga";
	}

	@GetMapping("/historia")
	public String historia(Model model) {
		logger.debug("Inicio historia");
		logger.debug("Fin historia");
		return "historia";
	}

	@GetMapping("/estadisticasPalmares")
	public String estadisticasPalmares(Model model) {
		logger.debug("Inicio estadisticasPalmares");
		logger.debug("Fin estadisticasPalmares");
		return "estadisticasPalmares";
	}

	@GetMapping("/obraSocial")
	public String obraSocial(Model model) {
		logger.debug("Inicio obraSocial");
		logger.debug("Fin obraSocial");
		return "obraSocial";
	}

	@GetMapping("/index")
	public String inicio(Model model) {
		logger.debug("Inicio inicio");
		// Lista de noticias
		List<NoticiaDTO> noticias = noticiaService.obtenerNoticiasParaMostrar();

		model.addAttribute("noticias", noticias);
		logger.debug("Fin inicio: noticias={}", noticias.size());
		return "index";
	}

	@GetMapping("/contacto")
	public String contacto(Model model) {
		logger.debug("Inicio contacto");
		logger.debug("Fin contacto");
		return "contacto";
	}

	@GetMapping("/tienda")
	public String tienda(Model model) {
		logger.debug("Inicio tienda");
		logger.debug("Fin tienda");
		return "tienda";
	}

	@PostMapping("/tienda/crear-pedido")
	public String crearPedido(@RequestParam String nombre,
			@RequestParam(required = false, defaultValue = "") String telefono,
			@RequestParam String email, @RequestParam(name = "prenda", required = false) List<String> prendas,
			@RequestParam(name = "cantidad", required = false) List<String> cantidades,
			@RequestParam(name = "talla", required = false) List<String> tallas,
			HttpServletRequest httpRequest) {
		// Privacidad: no se registra nombre ni email (formulario público,
		// sin usuario identificado al que asociar el log).
		logger.debug("Inicio crearPedido: prendas={}", prendas == null ? 0 : prendas.size());

		if (!formRateLimiter.permitir(httpRequest.getRemoteAddr())) {
			logger.warn("Pedido de tienda rechazado por limite de envios: ip={}", httpRequest.getRemoteAddr());
			logger.debug("Fin crearPedido: resultado=LIMITE_SUPERADO");
			return "redirect:/tienda?error=true";
		}

		if (!PedidoTiendaHelper.esPedidoValido(nombre, email, prendas, cantidades, tallas)) {
			logger.warn("Pedido invalido recibido");
			logger.debug("Fin crearPedido: resultado=INVALIDO");
			return "redirect:/tienda?error=true";
		}

		Optional<List<Integer>> cantidadesValidadas = PedidoTiendaHelper.parsearCantidadesValidas(cantidades);

		if (cantidadesValidadas.isEmpty()) {
			logger.warn("Cantidades fuera de rango en el pedido");
			logger.debug("Fin crearPedido: resultado=CANTIDAD_INVALIDA");
			return "redirect:/tienda?error=true";
		}

		String textoPedido = PedidoTiendaHelper.construirTextoPedido(nombre, telefono, email, prendas,
				cantidadesValidadas.get(), tallas);

		if (!comunicacionesService.enviarPedidoTienda(nombre, email, textoPedido)) {
			logger.warn("No se pudo enviar el pedido por email");
			logger.debug("Fin crearPedido: resultado=ERROR_ENVIO");
			return "redirect:/tienda?error=true";
		}

		logger.info("Pedido enviado por email correctamente");
		logger.debug("Fin crearPedido: resultado=OK");
		return "redirect:/tienda?pedido=ok";
	}

	// Método para obtener la lista de resultados y mostrarlos en una página HTML
	@GetMapping("/resultados")
	public String mostrarResultados(Model model) {
		logger.debug("Inicio mostrarResultados");
		List<ResultadoDTO> resultadosFutbol = partidoService.obtenerResultados("F");

		/*
		 * partidoService.obtenerResultados ya devuelve la lista agrupada
		 * por categoría (en el mismo orden de categorías del proyecto) y
		 * ordenada por fecha dentro de cada una; aquí solo la partimos en
		 * tramos consecutivos por categoría para que la plantilla pinte
		 * una sección/tabla por categoría, sin reordenar nada.
		 */
		Map<String, List<ResultadoDTO>> resultadosPorCategoria = new LinkedHashMap<>();
		for (ResultadoDTO resultado : resultadosFutbol) {
			resultadosPorCategoria
					.computeIfAbsent(resultado.getCategoria(), categoria -> new ArrayList<>())
					.add(resultado);
		}

		model.addAttribute("resultadosPorCategoria", resultadosPorCategoria);

		logger.debug("Fin mostrarResultados: total={}, categorias={}", resultadosFutbol.size(),
				resultadosPorCategoria.size());
		return "resultados";
	}

	@GetMapping("/categorias/{equipo}")
	public String categorias(@PathVariable String equipo, Model model) {
		logger.debug("Inicio categorias: equipo={}", equipo);
		String pantalla;

		// Equipo sin ningún jugador con equipo definitivo: "Plantillas en preparación" (reparto de septiembre)
		boolean enPreparacion = jugadoresService.plantillaEnPreparacion(equipo);
		model.addAttribute("plantillaEnPreparacion", enPreparacion);

		if (enPreparacion) {
			model.addAttribute("equipoEscuelita", new JugadorDTO());
			model.addAttribute("jugadores", new ArrayList<JugadorDTO>());
			model.addAttribute("staff", new ArrayList<CuerpoTecnicoDTO>());
			pantalla = equipo.contains("Esc") ? "plantillasEscuelas" : "plantilla";
		} else if (equipo.contains("Esc")) {
			// Las escuelitas tienen una foto en comun del equipo, no jugadores individuales
			List<JugadorDTO> jugadores = jugadoresService.obtenerJugadoresPorEquipo(equipo);
			if (jugadores != null && !jugadores.isEmpty()) {
				JugadorDTO equipoEscuelita = jugadores.get(0);
				model.addAttribute("equipoEscuelita", equipoEscuelita);
			} else {
				model.addAttribute("equipoEscuelita", new JugadorDTO());
			}

			pantalla = "plantillasEscuelas";
		} else {
			// Lista de jugadores
			List<JugadorDTO> jugadores = jugadoresService.obtenerJugadoresPorEquipo(equipo);
			model.addAttribute("jugadores", jugadores);
			// Cuerpo técnico
			List<CuerpoTecnicoDTO> staff = cuerpoTecnicoService.obtenerCuerpoTecnicoPorEquipo(equipo);
			model.addAttribute("staff", staff);

			pantalla = "plantilla";

			anadirEstadisticas(equipo, model);
		}

		model.addAttribute("categoria", equipo);

		logger.debug("Fin categorias: equipo={}, pantalla={}", equipo, pantalla);
		return pantalla;
	}

	/**
	 * Las estadísticas de la temporada solo para los equipos con estadísticas públicas (el mismo servicio que
	 * GET /api/public/equipos/{id}/estadisticas-temporada). Para el resto no se añade nada y la página queda como estaba.
	 */
	private void anadirEstadisticas(String nombreEquipo, Model model) {

		// Un fallo del cálculo (un dato raro, la base de datos lenta...) no tumba la página: se enseña la plantilla sin
		// la sección, como la de un equipo sin estadísticas públicas.
		try {
			calcularEstadisticas(nombreEquipo, model);
		} catch (RuntimeException e) {
			logger.error("No se pudieron calcular las estadísticas de la temporada: equipo={}", nombreEquipo, e);
			for (String atributo : new String[] { "estadisticas", "lideresGoles", "lideresMinutos", "lideresTarjetas",
					"jugadoresTabla", "iniciales" }) {
				model.asMap().remove(atributo);
			}
		}
	}

	private void calcularEstadisticas(String nombreEquipo, Model model) {

		EstadisticasTemporadaEquipoDTO estadisticas = estadisticasPublicasService.equipos().stream()
				.filter(e -> e.nombre() != null && e.nombre().equalsIgnoreCase(nombreEquipo.trim()))
				.map(EquipoEstadisticasPublicasDTO::equipoId)
				.findFirst()
				.map(estadisticasPublicasService::estadisticasEquipo)
				.orElse(null);

		if (estadisticas == null) {
			return;
		}

		model.addAttribute("estadisticas", estadisticas);
		model.addAttribute("lideresGoles", primeros(estadisticas.lideres().goles()));
		model.addAttribute("lideresMinutos", primeros(estadisticas.lideres().minutos()));
		model.addAttribute("lideresTarjetas", primeros(estadisticas.lideres().tarjetas()));

		// La tabla sale ordenada por goles (luego minutos y nombre); el navegador la reordena al pulsar las cabeceras.
		model.addAttribute("jugadoresTabla", estadisticas.jugadores().stream()
				.sorted(java.util.Comparator.comparingInt(JugadorFila::goles).reversed()
						.thenComparing(java.util.Comparator.comparingInt(JugadorFila::minutos).reversed())
						.thenComparing(JugadorFila::nombre, String.CASE_INSENSITIVE_ORDER))
				.toList());

		// Iniciales para quien no tiene foto (los menores nunca la tienen).
		Map<Long, String> iniciales = new java.util.HashMap<>();
		estadisticas.jugadores().forEach(j -> iniciales.put(j.jugadorId(), iniciales(j.nombre())));
		model.addAttribute("iniciales", iniciales);
	}

	private static List<JugadorFila> primeros(List<JugadorFila> lista) {
		return lista.stream().limit(3).toList();
	}

	private static String iniciales(String nombre) {

		String[] palabras = nombre == null ? new String[0] : nombre.trim().split("\\s+");
		StringBuilder iniciales = new StringBuilder();

		for (String palabra : palabras) {
			if (!palabra.isEmpty() && iniciales.length() < 2) {
				iniciales.appendCodePoint(palabra.codePointAt(0));
			}
		}

		return iniciales.toString();
	}

	@GetMapping("/ampliarNoticia/{id}")
	public String ampliarNoticia(@PathVariable int id, Model model) {
		logger.debug("Inicio ampliarNoticia: id={}", id);
		NoticiaDTO noticia = noticiaService.obtenerNoticiaPorId(id);
		model.addAttribute("noticia", noticia);


		logger.debug("Fin ampliarNoticia: id={}, encontrada={}", id, noticia != null);
		return "noticia";
	}

	@PostMapping("/enviar-email")
	public String enviarEmail(@RequestParam String nombre, @RequestParam String email, @RequestParam String mensaje,
			HttpServletRequest httpRequest) {
		// Privacidad: no se registra nombre ni email (formulario público,
		// sin usuario identificado al que asociar el log).
		logger.debug("Inicio enviarEmail");

		if (!formRateLimiter.permitir(httpRequest.getRemoteAddr())) {
			logger.warn("Mensaje de contacto rechazado por limite de envios: ip={}", httpRequest.getRemoteAddr());
			logger.debug("Fin enviarEmail: resultado=LIMITE_SUPERADO");
			return "redirect:/index";
		}

		if (mensaje != null && mensaje.length() > LONGITUD_MAXIMA_MENSAJE_CONTACTO) {
			logger.warn("Mensaje de contacto rechazado por longitud: longitud={}", mensaje.length());
			logger.debug("Fin enviarEmail: resultado=MENSAJE_DEMASIADO_LARGO");
			return "redirect:/index";
		}

		if (comunicacionesService.enviarMensajeContacto(nombre, email, mensaje)) {
			logger.info("Correo de contacto enviado correctamente");
		} else {
			logger.warn("No se pudo enviar el correo de contacto");
		}
		logger.debug("Fin enviarEmail");
		return "redirect:/index"; // Redirigir a la página de inicio después de enviar
	}

	@GetMapping("/listaEquipos/{deporte}")
	public String mostrarEquiposPorCategoria(@PathVariable String deporte, Model model) {
		logger.debug("Inicio mostrarEquiposPorCategoria: deporte={}", deporte);
		Map<String, List<EquipoDTO>> equiposPorCategoria = equipoService.obtenerEquiposAgrupadosPorCategoria(deporte);
		model.addAttribute("equiposPorCategoria", equiposPorCategoria);


		logger.debug("Fin mostrarEquiposPorCategoria: deporte={}, grupos={}", deporte, equiposPorCategoria.size());
		return "listaEquipos";
	}

	@GetMapping("/politicaPrivacidad")
	public String politicaPrivacidad(Model model) {
		logger.debug("Inicio politicaPrivacidad");

		logger.debug("Fin politicaPrivacidad");
		return "politicaPrivacidad";
	}

	@GetMapping("/todasNoticias")
	public String todasNoticias(Model model) {
		logger.debug("Inicio todasNoticias");
		List<NoticiaDTO> todas = noticiaService.obtenerTodas();
		model.addAttribute("noticias", todas);

		logger.debug("Fin todasNoticias: total={}", todas.size());
		return "todasNoticias";
	}

}
