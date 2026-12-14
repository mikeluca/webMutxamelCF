package com.mikedev.mutxamelcf.mvc.api;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.model.EquipoEstadisticasPublicasDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaEquipoDTO;
import com.mikedev.mutxamelcf.model.EstadisticasTemporadaJugadorDTO;
import com.mikedev.mutxamelcf.service.EstadisticasPublicasService;

/**
 * Estadísticas públicas de la temporada, sin sesión (docs/estadisticas-publicas.md). 404 si el equipo o el jugador no
 * tiene estadísticas públicas. Cache-Control público de 5 minutos.
 */
@RestController
@RequestMapping("/api/public")
public class PublicEstadisticasController {

    private static final CacheControl CACHE = CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic();

    private final EstadisticasPublicasService service;

    public PublicEstadisticasController(EstadisticasPublicasService service) {
        this.service = service;
    }

    /** GET /api/public/estadisticas/equipos: los equipos con estadísticas públicas. */
    @GetMapping("/estadisticas/equipos")
    public ResponseEntity<List<EquipoEstadisticasPublicasDTO>> equipos() {
        return ResponseEntity.ok().cacheControl(CACHE).body(service.equipos());
    }

    /** GET /api/public/equipos/{id}/estadisticas-temporada */
    @GetMapping("/equipos/{id}/estadisticas-temporada")
    public ResponseEntity<EstadisticasTemporadaEquipoDTO> equipo(@PathVariable Long id) {

        EstadisticasTemporadaEquipoDTO estadisticas = service.estadisticasEquipo(id);

        return estadisticas == null ? ResponseEntity.notFound().build()
                : ResponseEntity.ok().cacheControl(CACHE).body(estadisticas);
    }

    /** GET /api/public/jugadores/{id}/estadisticas-temporada */
    @GetMapping("/jugadores/{id}/estadisticas-temporada")
    public ResponseEntity<EstadisticasTemporadaJugadorDTO> jugador(@PathVariable Long id) {

        EstadisticasTemporadaJugadorDTO estadisticas = service.estadisticasJugador(id);

        return estadisticas == null ? ResponseEntity.notFound().build()
                : ResponseEntity.ok().cacheControl(CACHE).body(estadisticas);
    }
}
