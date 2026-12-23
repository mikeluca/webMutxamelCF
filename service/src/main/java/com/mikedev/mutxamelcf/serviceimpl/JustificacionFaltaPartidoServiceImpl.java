package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.JustificacionFaltaPartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.dao.UsuarioAppVinculoDao;
import com.mikedev.mutxamelcf.model.Convocatoria;
import com.mikedev.mutxamelcf.model.ConvocatoriaJugador;
import com.mikedev.mutxamelcf.model.JustificacionFaltaPartido;
import com.mikedev.mutxamelcf.model.JustificacionFaltaPartidoResponse;
import com.mikedev.mutxamelcf.model.JustificacionFaltaRequest;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.JustificacionFaltaPartidoService;

@Service
public class JustificacionFaltaPartidoServiceImpl implements JustificacionFaltaPartidoService {

	private static final Logger logger = LoggerFactory.getLogger(JustificacionFaltaPartidoServiceImpl.class);

	static final int MOTIVO_MINIMO = 3;
	static final int MOTIVO_MAXIMO = 500;

	/** Como mucho un aviso por jugador y partido en este tiempo. */
	static final Duration INTERVALO_AVISOS = Duration.ofMinutes(10);

	/** Valor de data["tipo"] del push que lleva al entrenador a editar la convocatoria. */
	static final String TIPO_PUSH_CONVOCATORIA_EDITAR = "CONVOCATORIA_EDITAR";

	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final DateTimeFormatter LIMITE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");

	private final JustificacionFaltaPartidoDao justificacionDao;
	private final PartidoDao partidoDao;
	private final ConvocatoriaDao convocatoriaDao;
	private final ConvocatoriaJugadorDao convocatoriaJugadorDao;
	private final EquipoGestionDao equipoGestionDao;
	private final UsuarioAppVinculoDao usuarioAppVinculoDao;
	private final ComunicacionService comunicacionService;
	private final Clock clock;
	private final TextosAvisos textos;
	private final IdiomasUsuarios idiomas;
	private final LimitadorAvisos limitadorAvisos;

	public JustificacionFaltaPartidoServiceImpl(
			JustificacionFaltaPartidoDao justificacionDao,
			PartidoDao partidoDao,
			ConvocatoriaDao convocatoriaDao,
			ConvocatoriaJugadorDao convocatoriaJugadorDao,
			EquipoGestionDao equipoGestionDao,
			UsuarioAppVinculoDao usuarioAppVinculoDao,
			ComunicacionService comunicacionService,
			Clock clock,
			TextosAvisos textos,
			IdiomasUsuarios idiomas) {

		this.textos = textos;
		this.idiomas = idiomas;

		this.justificacionDao = justificacionDao;
		this.partidoDao = partidoDao;
		this.convocatoriaDao = convocatoriaDao;
		this.convocatoriaJugadorDao = convocatoriaJugadorDao;
		this.equipoGestionDao = equipoGestionDao;
		this.usuarioAppVinculoDao = usuarioAppVinculoDao;
		this.comunicacionService = comunicacionService;
		this.clock = clock;
		this.limitadorAvisos = new LimitadorAvisos(clock, INTERVALO_AVISOS);
	}

	// ------------------------------------------------------------------
	// Justificar
	// ------------------------------------------------------------------

	@Override
	@Transactional
	public JustificacionFaltaPartidoResponse justificar(
			Long usuarioAppId, Long partidoId, JustificacionFaltaRequest request) {

		validarUsuario(usuarioAppId);

		if (partidoId == null || partidoId <= 0) {
			throw new IllegalArgumentException("El partido no es válido");
		}

		if (request == null || request.getJugadorId() == null) {
			throw new IllegalArgumentException("El jugador es obligatorio");
		}

		Long jugadorId = request.getJugadorId();

		// Serializa con otras justificaciones y con la edición de la convocatoria de este partido.
		partidoDao.bloquearPorId(partidoId);

		Partido partido = validarPuedeCambiar(usuarioAppId, partidoId, jugadorId);

		String motivo = validarMotivo(request.getMotivo());

		Convocatoria convocatoria = convocatoriaDao.obtenerPorPartidoId(partidoId);

		validarPlazo(partido, convocatoria);

		LocalDateTime ahora = LocalDateTime.now(clock);

		JustificacionFaltaPartido existente = justificacionDao.obtenerPorPartidoYJugador(partidoId, jugadorId);

		if (existente != null) {

			// Solo cambia el motivo: se guarda sin nuevo aviso.
			existente.setMotivo(motivo);
			existente.setUsuarioAppId(usuarioAppId);
			existente.setFechaCreacion(ahora);

			justificacionDao.actualizar(existente);

			logger.info("Ausencia a partido actualizada: partidoId={}, jugadorId={}", partidoId, jugadorId);

			return construirResponse(existente);
		}

		JustificacionFaltaPartido justificacion = new JustificacionFaltaPartido();

		justificacion.setPartidoId(partidoId);
		justificacion.setJugadorId(jugadorId);
		justificacion.setUsuarioAppId(usuarioAppId);
		justificacion.setMotivo(motivo);
		justificacion.setFechaCreacion(ahora);

		justificacion = justificacionDao.crear(justificacion);

		// Privacidad: ni el motivo ni nombres en el log.
		logger.info("Ausencia a partido justificada: partidoId={}, jugadorId={}", partidoId, jugadorId);

		avisarJustificacion(partido, convocatoria, jugadorId, motivo, usuarioAppId);

		return construirResponse(justificacion);
	}

	/*
	 * Avisos al cuerpo técnico tras una justificación NUEVA. El motivo va solo
	 * en la comunicación (dentro de la app); el push, que se ve en la pantalla
	 * bloqueada, no lo lleva.
	 */
	private void avisarJustificacion(
			Partido partido, Convocatoria convocatoria, Long jugadorId, String motivo, Long usuarioAppId) {

		String jugador = equipoGestionDao.obtenerNombreJugador(jugadorId);
		String rival = partido.getRival();

		ConvocatoriaJugador fila = convocatoria == null ? null
				: convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(convocatoria.getId(), jugadorId);

		// Un invitado de otro equipo: solo se avisa al entrenador que lo convocó (docs/convocatoria-invitados.md, §2.6).
		if (fila != null && fila.isInvitado()) {
			avisarDesestimacion(partido, convocatoria, fila, motivo, usuarioAppId);
			return;
		}

		boolean convocado = fila != null;

		if (!convocado) {

			if (repetido(partido.getId(), jugadorId, TipoAviso.JUSTIFICADA)) {
				return;
			}

			enviar(partido.getEquipoId(), usuarioAppId, Map.of(),
					idioma -> conMotivo(idioma, "ausencia.justificada", "ausencia.justificada.texto",
							motivo, "jugador", jugador, "rival", rival, "fecha", fecha(idioma, partido)));

			registrarAvisoTrasCommit(partido.getId(), jugadorId, TipoAviso.JUSTIFICADA);
			return;
		}

		if (hayDisponibles(partido, convocatoria)) {

			if (repetido(partido.getId(), jugadorId, TipoAviso.CONVOCADO_SUSTITUIR)) {
				return;
			}

			enviar(partido.getEquipoId(), usuarioAppId,
					Map.of("tipo", TIPO_PUSH_CONVOCATORIA_EDITAR,
							"convocatoriaId", String.valueOf(convocatoria.getId())),
					idioma -> conMotivo(idioma, "ausencia.convocado", "ausencia.convocado.texto",
							motivo, "jugador", jugador, "rival", rival, "fecha", fecha(idioma, partido)));

			registrarAvisoTrasCommit(partido.getId(), jugadorId, TipoAviso.CONVOCADO_SUSTITUIR);
			return;
		}

		// Nadie con quien sustituirlo: se le quita de la convocatoria. Este aviso se envía siempre.
		convocatoriaJugadorDao.eliminarPorConvocatoriaYJugador(convocatoria.getId(), jugadorId);

		enviar(partido.getEquipoId(), usuarioAppId, Map.of(),
				idioma -> conMotivo(idioma, "ausencia.quitado", "ausencia.quitado.texto",
						motivo, "jugador", jugador, "rival", rival, "fecha", fecha(idioma, partido)));

		registrarAvisoTrasCommit(partido.getId(), jugadorId, TipoAviso.QUITADO);
	}

	/**
	 * El aviso con el motivo que ha escrito la familia como párrafo aparte, solo en la bandeja: el push (que se ve en la
	 * pantalla bloqueada) lleva el texto sin él.
	 */
	private TextoAviso conMotivo(String idioma, String claveTitulo, String claveTexto, String motivo,
			String... parametros) {

		String base = textos.texto(idioma, claveTexto, parametros);

		return new TextoAviso(textos.texto(idioma, claveTitulo + ".titulo"), textos.conMotivo(idioma, base, motivo),
				base);
	}

	private String fecha(String idioma, Partido partido) {
		return textos.fecha(idioma, PlazoJustificacionPartido.dia(partido));
	}

	/* Quién convocó al invitado: el que lo invitó o, si la fila no lo guarda, el de la convocatoria. */
	private static Long quienInvito(ConvocatoriaJugador fila, Convocatoria convocatoria) {
		return fila.getUsuarioInvitaId() != null ? fila.getUsuarioInvitaId() : convocatoria.getUsuarioEntrenadorId();
	}

	private boolean esInvitadoAutorizado(Long partidoId, Long jugadorId) {

		Convocatoria convocatoria = convocatoriaDao.obtenerPorPartidoId(partidoId);

		if (convocatoria == null) {
			return false;
		}

		ConvocatoriaJugador fila = convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(convocatoria.getId(), jugadorId);

		return fila != null && fila.isInvitado() && fila.isConvocadoEfectivo();
	}

	/*
	 * El invitado desestimado sigue en la lista con su motivo, que solo ve quien lo convocó. A esa persona se le avisa
	 * para que pueda convocar a otro jugador: el motivo va en la bandeja; el push (pantalla bloqueada) no lo lleva.
	 */
	private void avisarDesestimacion(
			Partido partido, Convocatoria convocatoria, ConvocatoriaJugador fila, String motivo, Long usuarioAppId) {

		Long invitador = quienInvito(fila, convocatoria);

		if (invitador == null || invitador.equals(usuarioAppId)) {
			return;
		}

		String jugador = equipoGestionDao.obtenerNombreJugador(fila.getJugadorId());
		String equipo = equipoGestionDao.obtenerNombreEquipo(partido.getEquipoId());

		Map<String, String> datos = new java.util.LinkedHashMap<>();
		datos.put("tipo", "INVITACION_DESESTIMADA");
		datos.put("convocatoriaId", String.valueOf(convocatoria.getId()));
		datos.put("partidoId", String.valueOf(partido.getId()));
		datos.put("jugadorId", String.valueOf(fila.getJugadorId()));

		idiomas.crearPrivadaPorIdioma(comunicacionService, List.of(invitador), usuarioAppId, datos,
				idioma -> conMotivo(idioma, "invitacion.desestimada", "invitacion.desestimada.texto", motivo,
						"jugador", jugador, "equipo", equipo, "rival", partido.getRival(),
						"fecha", fecha(idioma, partido)));
	}

	/*
	 * Disponibles = jugadores del equipo que no están en la convocatoria y no
	 * tienen justificación para este partido.
	 */
	private boolean hayDisponibles(Partido partido, Convocatoria convocatoria) {

		Set<Long> ocupados = new HashSet<>();

		for (ConvocatoriaJugador convocado : convocatoriaJugadorDao.obtenerPorConvocatoria(convocatoria.getId())) {
			ocupados.add(convocado.getJugadorId());
		}

		for (JustificacionFaltaPartido justificada : justificacionDao.obtenerPorPartido(partido.getId())) {
			ocupados.add(justificada.getJugadorId());
		}

		return equipoGestionDao.obtenerJugadoresPorEquipo(partido.getEquipoId()).stream()
				.anyMatch(id -> !ocupados.contains(id));
	}

	// ------------------------------------------------------------------
	// Retirar
	// ------------------------------------------------------------------

	@Override
	@Transactional
	public void retirar(Long usuarioAppId, Long partidoId, Long jugadorId) {

		validarUsuario(usuarioAppId);

		if (partidoId == null || partidoId <= 0) {
			throw new IllegalArgumentException("El partido no es válido");
		}

		if (jugadorId == null || jugadorId <= 0) {
			throw new IllegalArgumentException("El jugador es obligatorio");
		}

		partidoDao.bloquearPorId(partidoId);

		Partido partido = validarPuedeCambiar(usuarioAppId, partidoId, jugadorId);

		validarPlazo(partido, convocatoriaDao.obtenerPorPartidoId(partidoId));

		if (justificacionDao.eliminar(partidoId, jugadorId) == 0) {
			throw new IllegalArgumentException("El jugador no tiene una ausencia justificada para este partido");
		}

		logger.info("Ausencia a partido retirada: partidoId={}, jugadorId={}", partidoId, jugadorId);

		if (repetido(partidoId, jugadorId, TipoAviso.RETIRADA)) {
			return;
		}

		String jugador = equipoGestionDao.obtenerNombreJugador(jugadorId);

		enviar(partido.getEquipoId(), usuarioAppId, Map.of(),
				idioma -> {
					String texto = textos.texto(idioma, "ausencia.retirada.texto", "jugador", jugador,
							"rival", partido.getRival(), "fecha", fecha(idioma, partido));

					return new TextoAviso(textos.texto(idioma, "ausencia.retirada.titulo"), texto, texto);
				});

		registrarAvisoTrasCommit(partidoId, jugadorId, TipoAviso.RETIRADA);
	}

	// ------------------------------------------------------------------
	// Consulta
	// ------------------------------------------------------------------

	@Override
	@Transactional(readOnly = true)
	public List<JustificacionFaltaPartidoResponse> obtener(Long usuarioAppId, Long partidoId) {

		validarUsuario(usuarioAppId);

		if (partidoId == null || partidoId <= 0) {
			throw new IllegalArgumentException("El partido no es válido");
		}

		Partido partido = partidoDao.obtenerPorId(partidoId);

		if (partido == null) {
			throw new IllegalArgumentException("El partido no existe");
		}

		if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, partido.getEquipoId())) {
			throw new SecurityException("No tienes permiso para consultar las ausencias de este equipo");
		}

		List<JustificacionFaltaPartidoResponse> respuesta = new ArrayList<>();

		Convocatoria convocatoria = convocatoriaDao.obtenerPorPartidoId(partidoId);

		for (JustificacionFaltaPartido justificacion : justificacionDao.obtenerPorPartido(partidoId)) {

			JustificacionFaltaPartidoResponse item = construirResponse(justificacion);

			// El motivo de la ausencia de un invitado solo lo ve el entrenador que lo convocó.
			ConvocatoriaJugador fila = convocatoria == null ? null
					: convocatoriaJugadorDao.obtenerPorConvocatoriaYJugador(convocatoria.getId(),
							justificacion.getJugadorId());

			if (fila != null && fila.isInvitado() && !usuarioAppId.equals(quienInvito(fila, convocatoria))) {
				item = new JustificacionFaltaPartidoResponse(item.partidoId(), item.jugadorId(), item.jugador(), null,
						item.fechaCreacion());
			}

			respuesta.add(item);
		}

		return respuesta;
	}

	// ------------------------------------------------------------------
	// Validaciones
	// ------------------------------------------------------------------

	/*
	 * Comprueba lo común a justificar y retirar. El vínculo va primero: quien
	 * no lo tiene recibe 403 sea cual sea el resto.
	 */
	private Partido validarPuedeCambiar(Long usuarioAppId, Long partidoId, Long jugadorId) {

		Partido partido = partidoDao.obtenerPorId(partidoId);

		if (partido == null) {
			throw new IllegalArgumentException("El partido no existe");
		}

		if (!usuarioAppVinculoDao.tieneVinculoConJugador(usuarioAppId.intValue(), jugadorId)) {
			throw new SecurityException("No tienes permiso para justificar la ausencia de este jugador");
		}

		if (!equipoGestionDao.perteneceJugadorAEquipo(jugadorId, partido.getEquipoId())
				&& !esInvitadoAutorizado(partidoId, jugadorId)) {
			throw new IllegalArgumentException("El jugador no pertenece al equipo de este partido");
		}

		if (partido.isCancelado()) {
			throw new IllegalArgumentException("El partido está cancelado");
		}

		if (partido.isSuspendido()) {
			throw new IllegalArgumentException("El partido está suspendido: no se puede justificar la ausencia");
		}

		return partido;
	}

	private void validarPlazo(Partido partido, Convocatoria convocatoria) {

		LocalDateTime limite = PlazoJustificacionPartido.limite(partido, convocatoria);

		if (limite == null || LocalDateTime.now(clock).isAfter(limite)) {
			throw new IllegalArgumentException(limite == null
					? "El partido no tiene fecha: no se puede justificar la ausencia"
					: "El plazo para justificar la ausencia terminó el " + LIMITE.format(limite));
		}
	}

	private static String validarMotivo(String texto) {

		String motivo = texto == null ? "" : texto.trim();

		if (motivo.length() < MOTIVO_MINIMO || motivo.length() > MOTIVO_MAXIMO) {
			throw new IllegalArgumentException("El motivo es obligatorio y debe tener entre " + MOTIVO_MINIMO
					+ " y " + MOTIVO_MAXIMO + " caracteres");
		}

		return motivo;
	}

	private static void validarUsuario(Long usuarioAppId) {

		if (usuarioAppId == null || usuarioAppId <= 0) {
			throw new SecurityException("Usuario no válido");
		}
	}

	// ------------------------------------------------------------------
	// Avisos
	// ------------------------------------------------------------------

	/** Qué aviso se manda al cuerpo técnico; el límite de 10 minutos es por tipo. */
	enum TipoAviso {
		JUSTIFICADA, CONVOCADO_SUSTITUIR, QUITADO, RETIRADA
	}

	private static String claveAviso(Long partidoId, Long jugadorId) {
		return partidoId + ":" + jugadorId;
	}

	/*
	 * true si el último aviso de este jugador y partido fue del MISMO tipo hace
	 * menos de 10 minutos. Un cambio de estado (justificar -> retirar, etc.)
	 * se avisa siempre.
	 */
	private boolean repetido(Long partidoId, Long jugadorId, TipoAviso tipo) {
		return !limitadorAvisos.permitir(claveAviso(partidoId, jugadorId), tipo.name());
	}

	/*
	 * El envío se anota en el limitador cuando la transacción ha confirmado: si
	 * se deshace, no consta ningún aviso enviado.
	 */
	private void registrarAvisoTrasCommit(Long partidoId, Long jugadorId, TipoAviso tipo) {

		Runnable registrar = () -> limitadorAvisos.registrar(claveAviso(partidoId, jugadorId), tipo.name());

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

	/** Solo para tests: el tipo del último aviso registrado para ese partido y jugador. */
	String ultimoTipoAviso(Long partidoId, Long jugadorId) {
		return limitadorAvisos.ultimoTipo(claveAviso(partidoId, jugadorId));
	}

	private void enviar(
			Long equipoId, Long usuarioAppId, Map<String, String> datosPush, Function<String, TextoAviso> texto) {

		List<Long> entrenadores = new ArrayList<>(equipoGestionDao.obtenerEntrenadoresPorEquipo(equipoId));

		// Sin ningún entrenador con cuenta, el aviso va a los coordinadores.
		if (entrenadores.isEmpty()) {

			entrenadores.addAll(equipoGestionDao.obtenerCoordinadores());

			if (entrenadores.isEmpty()) {
				logger.warn("Aviso de ausencia sin destinatarios: el equipo {} no tiene entrenadores ni hay coordinadores",
						equipoId);
				return;
			}
		}

		// Quien justifica puede ser también del cuerpo técnico: no se avisa a sí mismo.
		entrenadores.remove(usuarioAppId);

		if (entrenadores.isEmpty()) {
			return;
		}

		idiomas.crearPrivadaPorIdioma(comunicacionService, entrenadores, usuarioAppId, datosPush, texto);
	}

	private JustificacionFaltaPartidoResponse construirResponse(JustificacionFaltaPartido justificacion) {

		return new JustificacionFaltaPartidoResponse(
				justificacion.getPartidoId(),
				justificacion.getJugadorId(),
				equipoGestionDao.obtenerNombreJugador(justificacion.getJugadorId()),
				justificacion.getMotivo(),
				justificacion.getFechaCreacion());
	}
}
