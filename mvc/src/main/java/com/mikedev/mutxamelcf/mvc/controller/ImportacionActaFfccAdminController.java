package com.mikedev.mutxamelcf.mvc.controller;

import java.io.IOException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mikedev.mutxamelcf.model.ConfirmarActaRequest;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa;
import com.mikedev.mutxamelcf.model.ResultadoImportacionActa;
import com.mikedev.mutxamelcf.service.ImportacionActaFfccService;

/**
 * Importación del acta oficial de la FFCV de un partido del Primer Equipo. Los mismos permisos que "Importar partidos
 * FFCV" (/admin/ffcv/**: solo SUPER y ADMIN, ver SecurityConfig) y el mismo CSRF (cabecera X-CSRF-TOKEN). El archivo se
 * procesa en memoria y no se guarda.
 */
@RestController
@RequestMapping("/admin/ffcv/acta")
public class ImportacionActaFfccAdminController {

    private static final Logger logger = LoggerFactory.getLogger(ImportacionActaFfccAdminController.class);

    /** La página guardada de la FFCV ocupa ~1 MB (fotos en base64); esto solo evita archivos absurdos. */
    public static final long TAMANO_MAXIMO_BYTES = 5L * 1024 * 1024;

    private final ImportacionActaFfccService service;

    public ImportacionActaFfccAdminController(ImportacionActaFfccService service) {
        this.service = service;
    }

    @PostMapping("/previsualizar")
    public ResponseEntity<?> previsualizar(@RequestParam("archivo") MultipartFile archivo) {

        if (archivo == null || archivo.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "Selecciona la página del acta guardada desde ffcv.es");
        }

        if (archivo.getSize() > TAMANO_MAXIMO_BYTES) {
            return error(HttpStatus.BAD_REQUEST, "El archivo es demasiado grande para ser un acta");
        }

        try {

            return ResponseEntity.ok(service.previsualizar(archivo.getBytes()));

        } catch (IllegalArgumentException e) {

            return error(HttpStatus.BAD_REQUEST, e.getMessage());

        } catch (IOException e) {

            logger.error("No se pudo leer el acta subida: {}", e.getMessage());
            return error(HttpStatus.BAD_REQUEST, "No se pudo leer el archivo");

        } catch (Exception e) {

            logger.error("Error al previsualizar el acta de la FFCV: {}", e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error al procesar el archivo");
        }
    }

    /** La misma vista previa con el partido elegido de la lista (el acta ya leída vuelve del navegador). */
    @PostMapping("/partido")
    public ResponseEntity<?> elegirPartido(@RequestBody ConfirmarActaRequest request) {

        if (request == null || request.acta() == null) {
            return error(HttpStatus.BAD_REQUEST, "No hay ningún acta");
        }

        try {

            PrevisualizacionActa previa = service.previsualizar(request.acta(), request.partidoId());

            return ResponseEntity.ok(previa);

        } catch (IllegalArgumentException e) {

            return error(HttpStatus.BAD_REQUEST, e.getMessage());

        } catch (Exception e) {

            logger.error("Error al previsualizar el acta de la FFCV: {}", e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error al procesar el acta");
        }
    }

    @PostMapping("/confirmar")
    public ResponseEntity<?> confirmar(@RequestBody ConfirmarActaRequest request, Authentication authentication) {

        if (request == null || request.acta() == null) {
            return error(HttpStatus.BAD_REQUEST, "No hay nada que confirmar");
        }

        try {

            String usuario = authentication != null ? authentication.getName() : "desconocido";

            ResultadoImportacionActa resultado = service.confirmar(usuario, request);

            return ResponseEntity.ok(resultado);

        } catch (IllegalArgumentException e) {

            return error(HttpStatus.BAD_REQUEST, e.getMessage());

        } catch (Exception e) {

            logger.error("Error al confirmar la importación del acta de la FFCV: {}", e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error al guardar el acta");
        }
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("error", mensaje));
    }
}
