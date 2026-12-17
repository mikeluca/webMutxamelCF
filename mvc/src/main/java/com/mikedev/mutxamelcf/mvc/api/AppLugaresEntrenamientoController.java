package com.mikedev.mutxamelcf.mvc.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mikedev.mutxamelcf.serviceimpl.LugaresEntrenamiento;
import com.mikedev.mutxamelcf.serviceimpl.ZonaCampo;

/** Los lugares predefinidos de entrenamiento, para el desplegable de la app (así una opción nueva no obliga a sacar versión). */
@RestController
@RequestMapping("/api/app/lugares-entrenamiento")
public class AppLugaresEntrenamientoController {

    /** GET /api/app/lugares-entrenamiento → {"predefinidos": [...], "conZonas": [...], "zonas": [{"codigo", "nombre"}]} (con sesión). */
    @GetMapping
    public ResponseEntity<?> obtener(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Usuario no autenticado");
        }

        return ResponseEntity.ok(Map.of(
                "predefinidos", LugaresEntrenamiento.PREDEFINIDOS,
                "conZonas", LugaresEntrenamiento.CON_ZONAS,
                "zonas", ZonaCampo.comoLista()));
    }
}
