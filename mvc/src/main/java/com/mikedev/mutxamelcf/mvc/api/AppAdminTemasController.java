package com.mikedev.mutxamelcf.mvc.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.service.TemaAppService;

/**
 * Temas de la pantalla de arranque de la app (docs/temas-app.md), solo ADMIN_APP: el resto recibe 403.
 * GET devuelve la lista por fecha y el tema que sale hoy (con el ID del tema que gana).
 */
@RestController
@RequestMapping("/api/app/admin/temas")
public class AppAdminTemasController {

    private static final Logger logger = LoggerFactory.getLogger(AppAdminTemasController.class);

    static final String SOLO_ADMIN = "Los temas los gestiona el administrador de la app.";

    private final TemaAppService temaAppService;

    public AppAdminTemasController(TemaAppService temaAppService) {
        this.temaAppService = temaAppService;
    }

    @FunctionalInterface
    private interface Accion {
        ResponseEntity<?> ejecutar(Long usuarioId);
    }

    /** GET /api/app/admin/temas */
    @GetMapping
    public ResponseEntity<?> listar(Authentication authentication) {
        return ejecutar(authentication, id -> ResponseEntity.ok(temaAppService.listar()), "Error al obtener los temas");
    }

    /** POST /api/app/admin/temas */
    @PostMapping
    public ResponseEntity<?> crear(@RequestBody TemaAppRequest request, Authentication authentication) {
        return ejecutar(authentication,
                id -> ResponseEntity.status(HttpStatus.CREATED).body(temaAppService.crear(id, null, request)),
                "Error al crear el tema");
    }

    /** PUT /api/app/admin/temas/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @RequestBody TemaAppRequest request,
            Authentication authentication) {
        return ejecutar(authentication, usuario -> ResponseEntity.ok(temaAppService.actualizar(usuario, null, id, request)),
                "Error al actualizar el tema");
    }

    /** DELETE /api/app/admin/temas/{id}: 204. */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminar(@PathVariable Long id, Authentication authentication) {
        return ejecutar(authentication, usuario -> {
            temaAppService.eliminar(usuario, null, id);
            return ResponseEntity.noContent().build();
        }, "Error al borrar el tema");
    }

    private ResponseEntity<?> ejecutar(Authentication authentication, Accion accion, String errorGenerico) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");
        }

        try {

            Long usuarioId = Long.parseLong(authentication.getName());

            // Antes de nada, también en el GET: el listado es solo para el administrador
            if (!temaAppService.puedeGestionar(usuarioId)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(SOLO_ADMIN);
            }

            return accion.ejecutar(usuarioId);

        } catch (NumberFormatException e) {

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");

        } catch (SecurityException e) {

            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(SOLO_ADMIN);

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (Exception e) {

            logger.error(errorGenerico, e);

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorGenerico);
        }
    }
}
