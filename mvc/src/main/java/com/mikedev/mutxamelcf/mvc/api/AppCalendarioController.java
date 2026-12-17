package com.mikedev.mutxamelcf.mvc.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.model.CalendarioResponse;
import com.mikedev.mutxamelcf.model.PartidoDTO;
import com.mikedev.mutxamelcf.model.SesionEntrenamientoResponse;
import com.mikedev.mutxamelcf.service.PartidoService;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;
import com.mikedev.mutxamelcf.service.SesionEntrenamientoService;

/**
 * Endpoint combinado de calendario de un equipo: sesiones de
 * entrenamiento + partidos en el mismo rango de fechas, para que la
 * app pinte un mes completo con una sola llamada. Delega íntegramente
 * en SesionEntrenamientoService/PartidoService, ya expuestos por
 * separado en AppSesionEntrenamientoController/AppPartidoController.
 */
@RestController
@RequestMapping("/api/app/calendario")
public class AppCalendarioController {

    private final SesionEntrenamientoService sesionEntrenamientoService;
    private final PartidoService partidoService;
    private final PeriodoFestivoService periodoFestivoService;
    private final HorarioEntrenamientoService horarioEntrenamientoService;

    public AppCalendarioController(
            SesionEntrenamientoService sesionEntrenamientoService,
            PartidoService partidoService,
            PeriodoFestivoService periodoFestivoService,
            HorarioEntrenamientoService horarioEntrenamientoService) {

        this.periodoFestivoService = periodoFestivoService;
        this.horarioEntrenamientoService = horarioEntrenamientoService;

        this.sesionEntrenamientoService = sesionEntrenamientoService;
        this.partidoService = partidoService;
    }

    /**
     * GET /api/app/calendario?equipoId=1&desde=2026-10-01&hasta=2026-10-31[&jugadorId=5]
     *
     * Si se indica jugadorId (vista jugador/familiar), cada sesión de
     * entrenamiento devuelta indica si ESE jugador ya ha justificado su
     * falta (y, si la sesión ya ha pasado, su asistencia), y cada
     * partido indica si está convocado a él (null si el partido
     * todavía no tiene convocatoria creada). El llamante debe estar
     * vinculado a ese jugador.
     */
    @GetMapping
    public ResponseEntity<?> obtenerCalendario(
            @RequestParam Long equipoId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long jugadorId,
            Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");
        }

        try {

            RangoFechasHelper.validar(desde, hasta);

            Long usuarioId = Long.parseLong(authentication.getName());

            List<SesionEntrenamientoResponse> sesiones = jugadorId != null
                    ? sesionEntrenamientoService.obtenerPorEquipoYRangoParaJugador(
                            usuarioId, equipoId, desde, hasta, jugadorId)
                    : sesionEntrenamientoService.obtenerPorEquipoYRango(usuarioId, equipoId, desde, hasta);

            List<PartidoDTO> partidos = jugadorId != null
                    ? partidoService.obtenerPorEquipoYRangoFechas(equipoId, desde, hasta, jugadorId)
                    : partidoService.obtenerPorEquipoYRangoFechas(equipoId, desde, hasta);

            CalendarioResponse respuesta = new CalendarioResponse(sesiones, partidos);

            // Los festivos del equipo en el rango (para pintarlos) y si quien pregunta puede editar el horario semanal
            respuesta.setFestivos(periodoFestivoService.festivosDeEquipo(equipoId, desde, hasta));
            respuesta.setPuedeGestionarHorario(horarioEntrenamientoService.puedeGestionarHorario(usuarioId));

            return ResponseEntity.ok(respuesta);

        } catch (NumberFormatException e) {

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");

        } catch (SecurityException e) {

            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());

        } catch (IllegalArgumentException e) {

            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());

        } catch (Exception e) {

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error al obtener el calendario");
        }
    }

}
