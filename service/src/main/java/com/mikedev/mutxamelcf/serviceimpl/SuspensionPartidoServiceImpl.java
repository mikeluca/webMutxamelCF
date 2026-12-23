package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mikedev.mutxamelcf.dao.ConvocatoriaDao;
import com.mikedev.mutxamelcf.dao.ConvocatoriaJugadorDao;
import com.mikedev.mutxamelcf.dao.EquipoDao;
import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.PartidoDao;
import com.mikedev.mutxamelcf.dao.PartidoEstadisticaJugadorDao;
import com.mikedev.mutxamelcf.dao.PartidoLiveEventoDao;
import com.mikedev.mutxamelcf.model.Convocatoria;
import com.mikedev.mutxamelcf.model.ConvocatoriaJugador;
import com.mikedev.mutxamelcf.model.Equipo;
import com.mikedev.mutxamelcf.model.EstadoInvitacion;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.PartidoLiveEvento;
import com.mikedev.mutxamelcf.model.RivalRetirado;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;
import com.mikedev.mutxamelcf.service.SuspensionPartidoService;

@Service
public class SuspensionPartidoServiceImpl implements SuspensionPartidoService {

    private static final Logger logger = LoggerFactory.getLogger(SuspensionPartidoServiceImpl.class);

    static final String MENSAJE_CON_RESULTADO =
            "Este partido ya tiene resultado. Bórralo antes de marcarlo como suspendido.";
    static final String MENSAJE_CANCELADO = "Este partido está cancelado: no se puede suspender.";

    private final PartidoDao partidoDao;
    private final EquipoGestionDao equipoGestionDao;
    private final EquipoDao equipoDao;
    private final PartidoLiveEventoDao eventoDao;
    private final PartidoEstadisticaJugadorDao estadisticaDao;
    private final ConvocatoriaDao convocatoriaDao;
    private final ConvocatoriaJugadorDao convocatoriaJugadorDao;
    private final ComunicacionService comunicacionService;
    private final EstadisticasPublicasService estadisticasPublicas;
    private final TextosAvisos textos;
    private final IdiomasUsuarios idiomas;
    private final Clock clock;

    public SuspensionPartidoServiceImpl(PartidoDao partidoDao, EquipoGestionDao equipoGestionDao, EquipoDao equipoDao,
            PartidoLiveEventoDao eventoDao, PartidoEstadisticaJugadorDao estadisticaDao, ConvocatoriaDao convocatoriaDao,
            ConvocatoriaJugadorDao convocatoriaJugadorDao, ComunicacionService comunicacionService,
            EstadisticasPublicasService estadisticasPublicas, TextosAvisos textos,
            IdiomasUsuarios idiomas, Clock clock) {
        this.partidoDao = partidoDao;
        this.equipoGestionDao = equipoGestionDao;
        this.equipoDao = equipoDao;
        this.eventoDao = eventoDao;
        this.estadisticaDao = estadisticaDao;
        this.convocatoriaDao = convocatoriaDao;
        this.convocatoriaJugadorDao = convocatoriaJugadorDao;
        this.comunicacionService = comunicacionService;
        this.estadisticasPublicas = estadisticasPublicas;
        this.textos = textos;
        this.idiomas = idiomas;
        this.clock = clock;
    }

    // ---- Marcar y quitar ---------------------------------------------------------------------------------------------

    @Override
    @Transactional
    public Partido suspender(Long usuarioAppId, Long partidoId, String motivo, boolean avisar) {

        Partido partido = cargarConPermiso(usuarioAppId, partidoId);

        return marcar(partido, motivo, avisar, usuarioAppId);
    }

    @Override
    @Transactional
    public Partido suspenderComoAdmin(Long partidoId, String motivo, boolean avisar) {

        return marcar(cargar(partidoId), motivo, avisar, null);
    }

    @Override
    @Transactional
    public Partido quitarSuspension(Long usuarioAppId, Long partidoId) {

        Partido partido = cargarConPermiso(usuarioAppId, partidoId);

        return quitar(partido);
    }

    @Override
    @Transactional
    public Partido quitarSuspensionComoAdmin(Long partidoId) {

        return quitar(cargar(partidoId));
    }

    private Partido marcar(Partido partido, String motivo, boolean avisar, Long autorId) {

        String limpio = limpiarMotivo(motivo);

        if (partido.isCancelado()) {
            throw new IllegalArgumentException(MENSAJE_CANCELADO);
        }

        if (partido.isRivalRetirado()) {
            throw new IllegalArgumentException(RivalRetirado.MENSAJE);
        }

        // Un directo empezado y sin terminar (lo normal) se puede suspender: sus goles estan en PARTIDOS y se limpian.
        // Con el directo ya en FINAL, o con un resultado por otra via, no.
        List<PartidoLiveEvento> eventos = eventoDao.obtenerNoAnuladosPorPartido(partido.getId());
        boolean directoTerminado = eventos.stream().anyMatch(e -> PartidoLiveEvento.FINAL.equals(e.getTipo()));
        boolean directoEmpezado = eventos.stream().anyMatch(e -> PartidoLiveEvento.INICIO.equals(e.getTipo()));

        if (directoTerminado || (!directoEmpezado && CriterioResultadoPartido.tieneResultado(partido))) {
            throw new IllegalArgumentException(MENSAJE_CON_RESULTADO);
        }

        boolean yaEstaba = partido.isSuspendido();

        partidoDao.suspender(partido.getId(), limpio, LocalDateTime.now(clock));

        if (directoEmpezado) {
            estadisticasPublicas.vaciarCache();
        }

        partido.setSuspendido(true);
        partido.setMotivoSuspension(limpio);
        partido.setGolesFavor(null);
        partido.setGolesContra(null);
        partido.setResultado(null);

        logger.info("Partido suspendido: partidoId={}, equipoId={}, conMotivo={}, yaEstaba={}, avisar={}",
                partido.getId(), partido.getEquipoId(), limpio != null, yaEstaba, avisar);

        if (avisar) {
            despuesDelCommit(() -> avisar(partido, limpio, autorId));
        }

        return partido;
    }

    private Partido quitar(Partido partido) {

        if (partido.isSuspendido()) {
            partidoDao.quitarSuspension(partido.getId());
            partido.setSuspendido(false);
            partido.setMotivoSuspension(null);
            logger.info("Suspension quitada a mano: partidoId={}", partido.getId());
        }

        return partido;
    }

    // ---- Vuelve solo a ser un partido normal -------------------------------------------------------------------------

    @Override
    @Transactional
    public boolean reactivarSiProcede(Partido partido, LocalDate diaAntes, LocalDate diaAhora, boolean tieneResultado) {

        if (partido == null || partido.getId() == null || !partido.isSuspendido()) {
            return false;
        }

        boolean cambioDeDia = diaAntes != null && diaAhora != null && !diaAntes.equals(diaAhora);

        if (!cambioDeDia && !tieneResultado) {
            return false;
        }

        partidoDao.quitarSuspension(partido.getId());
        partido.setSuspendido(false);
        partido.setMotivoSuspension(null);

        if (cambioDeDia) {
            reiniciarDirecto(partido);
        } else {
            anularDirectoSinTerminar(partido);
        }

        logger.info("Partido suspendido que vuelve a ser normal: partidoId={}, motivo={}", partido.getId(),
                cambioDeDia ? "cambio de dia" : "resultado");

        return true;
    }

    /*
     * Se suspendio con el directo a medias (INICIO sin FINAL) y ahora alguien pone el resultado final sin cambiar el dia:
     * el partido esta jugado, asi que esos eventos no pueden seguir contando (la ficha y la portada lo calcularian como
     * en juego, con marcador parcial y reloj). Quedan anulados, sin borrarse. No se tocan el aviso de resultado ni las
     * estadisticas de los jugadores. Con un directo ya terminado (FINAL) o sin directo no se hace nada.
     */
    private void anularDirectoSinTerminar(Partido partido) {

        List<PartidoLiveEvento> eventos = eventoDao.obtenerNoAnuladosPorPartido(partido.getId());

        boolean empezado = eventos.stream().anyMatch(e -> PartidoLiveEvento.INICIO.equals(e.getTipo()));
        boolean terminado = eventos.stream().anyMatch(e -> PartidoLiveEvento.FINAL.equals(e.getTipo()));

        if (!empezado || terminado) {
            return;
        }

        LocalDateTime ahora = LocalDateTime.now(clock);
        int anulados = 0;

        for (PartidoLiveEvento evento : eventos) {
            anulados += eventoDao.anular(evento.getId(), ahora);
        }

        if (anulados > 0) {
            estadisticasPublicas.vaciarCache();
        }
    }

    /*
     * Con el nuevo dia, un directo a medias de la primera fecha no tiene sentido (el reloj contaria desde el primer
     * dia): sus eventos quedan anulados (no se borran) y las estadisticas se recalculan. El recordatorio de resultado
     * vuelve a poder enviarse con la fecha nueva.
     */
    private void reiniciarDirecto(Partido partido) {

        LocalDateTime ahora = LocalDateTime.now(clock);
        int anulados = 0;

        for (PartidoLiveEvento evento : eventoDao.obtenerNoAnuladosPorPartido(partido.getId())) {
            anulados += eventoDao.anular(evento.getId(), ahora);
        }

        if (anulados > 0) {
            // Sin eventos vigentes no queda ninguna estadistica que contar.
            estadisticaDao.eliminarPorPartido(partido.getId());
            estadisticasPublicas.vaciarCache();
        }

        partidoDao.actualizarAvisoResultadoEnviado(partido.getId(), false);
        partido.setAvisoResultadoEnviado(false);
    }

    // ---- Aviso ---------------------------------------------------------------------------------------------------------

    /*
     * Un aviso firmado por el club al equipo (jugadores, familias y cuerpo tecnico, menos quien lo marca) y a los
     * jugadores de otros equipos con la invitacion aceptada, sin duplicados. Sale despues del commit: un fallo al avisar
     * no deshace la suspension.
     */
    private void avisar(Partido partido, String motivo, Long autorId) {

        try {

            Set<Long> destinatarios = new LinkedHashSet<>();

            for (Long jugadorId : equipoGestionDao.obtenerJugadoresPorEquipo(partido.getEquipoId())) {
                destinatarios.addAll(equipoGestionDao.obtenerUsuariosPorJugador(jugadorId));
                destinatarios.addAll(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(jugadorId));
            }

            Set<Long> cuerpoTecnico = new LinkedHashSet<>(equipoGestionDao.obtenerEntrenadoresPorEquipo(partido.getEquipoId()));
            cuerpoTecnico.remove(autorId);
            destinatarios.addAll(cuerpoTecnico);

            Convocatoria convocatoria = convocatoriaDao.obtenerPorPartidoId(partido.getId());

            if (convocatoria != null) {
                for (ConvocatoriaJugador fila : convocatoriaJugadorDao.obtenerTodasPorConvocatoria(convocatoria.getId())) {

                    if (fila.isInvitado() && fila.getEstadoInvitacion() == EstadoInvitacion.AUTORIZADO) {
                        destinatarios.addAll(equipoGestionDao.obtenerUsuariosPorJugador(fila.getJugadorId()));
                        destinatarios.addAll(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(fila.getJugadorId()));
                    }
                }
            }

            destinatarios.remove(null);

            if (destinatarios.isEmpty()) {
                return;
            }

            Equipo equipo = equipoDao.obtenerEquipoPorId(partido.getEquipoId());
            String nombreEquipo = equipo != null ? equipo.getNombre() : "";
            String rival = partido.getRival() == null ? "" : partido.getRival();
            LocalDate dia = PlazoJustificacionPartido.dia(partido);

            idiomas.crearPrivadaDelClubPorIdioma(comunicacionService, destinatarios, null, idioma -> {

                String texto = textos.texto(idioma, "partidoSuspendido.texto", "equipo", nombreEquipo, "rival", rival,
                        "fecha", dia == null ? "" : textos.fecha(idioma, dia));

                if (motivo != null) {
                    texto = texto + " " + textos.texto(idioma, "partidoSuspendido.motivo", "motivo", motivo);
                }

                return new TextoAviso(textos.texto(idioma, "partidoSuspendido.titulo"), texto);
            });

        } catch (RuntimeException e) {
            logger.error("No se ha podido enviar el aviso de la suspension del partido {}", partido.getId(), e);
        }
    }

    // ---- Utilidades ------------------------------------------------------------------------------------------------------

    private Partido cargar(Long partidoId) {

        if (partidoId == null) {
            throw new IllegalArgumentException("El ID del partido es obligatorio");
        }

        Partido partido = partidoDao.obtenerPorId(partidoId);

        if (partido == null) {
            throw new IllegalArgumentException("El partido no existe");
        }

        return partido;
    }

    private Partido cargarConPermiso(Long usuarioAppId, Long partidoId) {

        if (usuarioAppId == null) {
            throw new SecurityException("Usuario no autenticado");
        }

        Partido partido = cargar(partidoId);

        if (!equipoGestionDao.puedeGestionarEquipo(usuarioAppId, partido.getEquipoId())) {
            throw new SecurityException("El usuario no puede gestionar este equipo");
        }

        return partido;
    }

    static String limpiarMotivo(String motivo) {

        if (motivo == null || motivo.isBlank()) {
            return null;
        }

        String limpio = motivo.trim();

        if (limpio.length() > LONGITUD_MAXIMA_MOTIVO) {
            throw new IllegalArgumentException(
                    "El motivo no puede tener más de " + LONGITUD_MAXIMA_MOTIVO + " caracteres");
        }

        return limpio;
    }

    private static void despuesDelCommit(Runnable accion) {

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });

        } else {

            accion.run();
        }
    }
}
