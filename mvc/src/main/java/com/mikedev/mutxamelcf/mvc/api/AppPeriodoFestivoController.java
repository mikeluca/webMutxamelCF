package com.mikedev.mutxamelcf.mvc.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.model.PeriodoFestivoOperacionResponse;
import com.mikedev.mutxamelcf.model.PeriodoFestivoRequest;
import com.mikedev.mutxamelcf.service.PeriodoFestivoService;

/**
 * Periodos festivos desde la app (docs/periodos-festivos.md): solo coordinadores y ADMIN_APP. Crear, editar y borrar
 * devuelven el resumen de la operación (entrenamientos borrados, cancelados, equipos avisados y regenerados).
 */
@RestController
public class AppPeriodoFestivoController {

    private static final String SOLO_COORDINADORES = "Solo los coordinadores pueden gestionar los periodos festivos";

    private final PeriodoFestivoService periodoFestivoService;

    public AppPeriodoFestivoController(PeriodoFestivoService periodoFestivoService) {
        this.periodoFestivoService = periodoFestivoService;
    }

    /**
     * GET /api/app/periodos-festivos?temporadaId=&incluirSoloTema= (por defecto, la temporada activa). Los periodos «solo
     * tema» solo salen con {@code incluirSoloTema=true}, que manda la app 1.0.19 o posterior; la 1.0.18 no conoce el
     * parámetro y no los ve (los pintaría como festivos).
     */
    @GetMapping("/api/app/periodos-festivos")
    public ResponseEntity<?> listar(@RequestParam(required = false) Long temporadaId,
            @RequestParam(defaultValue = "false") boolean incluirSoloTema, Authentication authentication) {
        return ejecutar(authentication,
                usuarioId -> ResponseEntity.ok(periodoFestivoService.listar(temporadaId, incluirSoloTema)),
                true, "Error al obtener los periodos festivos");
    }

    /** POST /api/app/periodos-festivos */
    @PostMapping("/api/app/periodos-festivos")
    public ResponseEntity<?> crear(@RequestBody PeriodoFestivoRequest request, Authentication authentication) {
        return ejecutar(authentication, usuarioId -> {
            PeriodoFestivoOperacionResponse resultado = periodoFestivoService.crear(usuarioId, null, request);
            return ResponseEntity.status(HttpStatus.CREATED).body(resultado);
        }, false, "Error al crear el periodo festivo");
    }

    /** PUT /api/app/periodos-festivos/{id} */
    @PutMapping("/api/app/periodos-festivos/{id}")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @RequestBody PeriodoFestivoRequest request,
            Authentication authentication) {
        return ejecutar(authentication,
                usuarioId -> ResponseEntity.ok(periodoFestivoService.actualizar(usuarioId, null, id, request)), false,
                "Error al actualizar el periodo festivo");
    }

    /** DELETE /api/app/periodos-festivos/{id}: 200 con el resumen (no 204: la app lo enseña). */
    @DeleteMapping("/api/app/periodos-festivos/{id}")
    public ResponseEntity<?> eliminar(@PathVariable Long id, Authentication authentication) {
        return ejecutar(authentication,
                usuarioId -> ResponseEntity.ok(periodoFestivoService.eliminar(usuarioId, null, id)), false,
                "Error al borrar el periodo festivo");
    }

    /**
     * GET /api/app/categorias-edad: las categorías en el orden del club (de menor a mayor edad), para elegirlas en el
     * formulario de festivos.
     */
    @GetMapping("/api/app/categorias-edad")
    public ResponseEntity<?> categorias(Authentication authentication) {
        return ejecutar(authentication, usuarioId -> {
            List<String> categorias = periodoFestivoService.categorias();
            return ResponseEntity.ok(categorias);
        }, false, "Error al obtener las categorías");
    }

    @FunctionalInterface
    private interface Accion {
        ResponseEntity<?> ejecutar(Long usuarioId);
    }

    private ResponseEntity<?> ejecutar(Authentication authentication, Accion accion, boolean exigirPermisoAntes,
            String errorGenerico) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");
        }

        try {

            Long usuarioId = Long.parseLong(authentication.getName());

            if (exigirPermisoAntes && !periodoFestivoService.puedeGestionar(usuarioId)) {
                throw new SecurityException(SOLO_COORDINADORES);
            }

            return accion.ejecutar(usuarioId);

        } catch (NumberFormatException e) {

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");

        } catch (SecurityException e) {

            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());

        } catch (IllegalArgumentException e) {

            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());

        } catch (Exception e) {

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorGenerico);
        }
    }
}
