package com.mikedev.mutxamelcf.serviceimpl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.HorarioAvisoPendienteDao;
import com.mikedev.mutxamelcf.dao.HorarioEntrenamientoDao;
import com.mikedev.mutxamelcf.model.HorarioEntrenamiento;
import com.mikedev.mutxamelcf.service.ComunicacionService;

/**
 * El aviso de "horario de entrenamientos cambiado". Cada cambio del horario semanal de un equipo lo marca en
 * HORARIO_AVISOS_PENDIENTES; pasados {@link #ESPERA} desde el último cambio sale UN aviso con el horario completo,
 * aunque coordinación haya hecho varios cambios seguidos. Va firmado por el club (sin autor), como el de festivo, a los
 * jugadores y familias del equipo y a su cuerpo técnico (menos quien hizo el cambio).
 */
@Component
public class AvisosCambioHorario {

    private static final Logger logger = LoggerFactory.getLogger(AvisosCambioHorario.class);

    /** Tiempo sin nuevos cambios antes de avisar. */
    static final Duration ESPERA = Duration.ofMinutes(10);

    private final HorarioAvisoPendienteDao avisoPendienteDao;
    private final HorarioEntrenamientoDao horarioDao;
    private final EquipoGestionDao equipoGestionDao;
    private final ComunicacionService comunicacionService;
    private final TextosAvisos textos;
    private final IdiomasUsuarios idiomas;
    private final Clock clock;

    public AvisosCambioHorario(HorarioAvisoPendienteDao avisoPendienteDao, HorarioEntrenamientoDao horarioDao,
            EquipoGestionDao equipoGestionDao, ComunicacionService comunicacionService, TextosAvisos textos,
            IdiomasUsuarios idiomas, Clock clock) {
        this.avisoPendienteDao = avisoPendienteDao;
        this.horarioDao = horarioDao;
        this.equipoGestionDao = equipoGestionDao;
        this.comunicacionService = comunicacionService;
        this.textos = textos;
        this.idiomas = idiomas;
        this.clock = clock;
    }

    /**
     * Envía el aviso de los equipos con el último cambio hace más de 10 minutos y borra su registro. Si el envío falla se
     * registra el error y el registro se borra igualmente (no se reintenta en bucle). Devuelve cuántos equipos ha tratado.
     */
    public int enviarPendientes() {

        Timestamp limite = Timestamp.valueOf(LocalDateTime.now(clock).minus(ESPERA));

        List<Long> equipos = avisoPendienteDao.obtenerEquiposConCambioAnteriorA(limite);

        for (Long equipoId : equipos) {

            try {

                avisar(equipoId);

            } catch (RuntimeException e) {

                logger.error("No se ha podido enviar el aviso de cambio de horario del equipo {}", equipoId, e);

            } finally {

                avisoPendienteDao.eliminarSiNoHayCambiosPosteriores(equipoId, limite);
            }
        }

        return equipos.size();
    }

    private void avisar(Long equipoId) {

        List<Long> jugadores = equipoGestionDao.obtenerJugadoresPorEquipo(equipoId);

        // Un equipo sin jugadores activos no se avisa
        if (jugadores.isEmpty()) {
            return;
        }

        Set<Long> destinatarios = new LinkedHashSet<>();

        for (Long jugadorId : jugadores) {
            destinatarios.addAll(equipoGestionDao.obtenerUsuariosPorJugador(jugadorId));
            destinatarios.addAll(equipoGestionDao.obtenerUsuariosFamiliaresPorJugador(jugadorId));
        }

        Set<Long> cuerpoTecnico = new LinkedHashSet<>(equipoGestionDao.obtenerEntrenadoresPorEquipo(equipoId));
        Long autor = horarioDao.obtenerUltimoUsuarioQueActualizo(equipoId);

        if (autor != null) {
            cuerpoTecnico.remove(autor);
        }

        destinatarios.addAll(cuerpoTecnico);

        if (destinatarios.isEmpty()) {
            return;
        }

        String equipo = equipoGestionDao.obtenerNombreEquipo(equipoId);
        List<HorarioEntrenamiento> horarios = horarioDao.obtenerActivosPorEquipo(equipoId);

        idiomas.crearPrivadaDelClubPorIdioma(comunicacionService, destinatarios, null, idioma -> {

            String texto = horarios.isEmpty()
                    ? textos.texto(idioma, "horario.cambio.sinHorario", "equipo", equipo)
                    : textos.texto(idioma, "horario.cambio.texto", "equipo", equipo, "horario",
                            componerHorario(idioma, horarios));

            return new TextoAviso(textos.texto(idioma, "horario.cambio.titulo"), texto);
        });
    }

    /**
     * El horario en una frase: los días de lunes a domingo en minúsculas, los que comparten hora y lugar juntos y los
     * bloques separados por "; ". Ejemplo: "lunes y miércoles de 18:00 a 19:30 (Els Oms); viernes a las 17:30 (Hogar
     * Provincial)". Sin hora de fin, "a las HH:mm"; sin lugar, sin paréntesis.
     */
    String componerHorario(String idioma, List<HorarioEntrenamiento> horarios) {

        List<HorarioEntrenamiento> ordenados = new ArrayList<>(horarios);
        ordenados.sort(Comparator.comparing(HorarioEntrenamiento::getDiaSemana)
                .thenComparing(h -> h.getHora() == null ? "" : h.getHora()));

        // Un bloque por cada combinación de hora, hora de fin y lugar, en el orden de su primer día
        Map<String, List<HorarioEntrenamiento>> bloques = new LinkedHashMap<>();

        for (HorarioEntrenamiento h : ordenados) {
            String clave = texto(h.getHora()) + "|" + texto(h.getHoraFin()) + "|" + texto(h.getLugar());
            bloques.computeIfAbsent(clave, k -> new ArrayList<>()).add(h);
        }

        List<String> frases = new ArrayList<>();

        for (List<HorarioEntrenamiento> bloque : bloques.values()) {

            HorarioEntrenamiento primero = bloque.get(0);

            List<String> dias = bloque.stream()
                    .map(h -> textos.texto(idioma, "horario.dia." + h.getDiaSemana())).toList();

            String lugar = primero.getLugar() == null || primero.getLugar().isBlank() ? ""
                    : " (" + primero.getLugar().trim() + ")";

            boolean conFin = primero.getHoraFin() != null && !primero.getHoraFin().isBlank();

            frases.add(textos.texto(idioma, conFin ? "horario.bloque.conFin" : "horario.bloque.sinFin",
                    "dias", textos.lista(idioma, dias), "desde", hora(primero.getHora()),
                    "hasta", conFin ? hora(primero.getHoraFin()) : "", "lugar", lugar));
        }

        return String.join("; ", frases);
    }

    private String hora(String guardada) {

        LocalTime hora = HoraTexto.leer(guardada);

        return hora != null ? textos.hora(hora) : texto(guardada);
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
