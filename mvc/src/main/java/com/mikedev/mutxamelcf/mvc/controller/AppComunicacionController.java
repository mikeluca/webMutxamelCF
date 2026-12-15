package com.mikedev.mutxamelcf.mvc.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.ComunicacionImagen;
import com.mikedev.mutxamelcf.model.ComunicacionRequest;
import com.mikedev.mutxamelcf.model.ComunicacionResponse;
import com.mikedev.mutxamelcf.model.DestinatarioComunicacionResponse;
import com.mikedev.mutxamelcf.model.MensajeConversacionResponse;
import com.mikedev.mutxamelcf.service.ComunicacionService;
import com.mikedev.mutxamelcf.util.ImageUtils;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/app/comunicaciones")
public class AppComunicacionController {

        /** Como el de Spring Boot: un campo desconocido en el JSON de "datos" no es un error. */
        private static final ObjectMapper MAPPER = new ObjectMapper()
                        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        private final ComunicacionService comunicacionService;

        public AppComunicacionController(
                        ComunicacionService comunicacionService) {

                this.comunicacionService = comunicacionService;
        }

        /**
         * Crear una comunicación.
         *
         * POST /api/app/comunicaciones
         */
        @PostMapping
        public ResponseEntity<?> crear(
                        @Valid @RequestBody ComunicacionRequest request,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        Comunicacion comunicacion = new Comunicacion();

                        comunicacion.setTitulo(
                                        request.getTitulo());

                        comunicacion.setContenido(
                                        request.getContenido());

                        Comunicacion creada = comunicacionService.crear(
                                        comunicacion,
                                        request.getEquipoIds(),
                                        request.getCategorias(),
                                        request.getDestinatariosIds(),
                                        usuarioId);

                        return ResponseEntity
                                        .status(HttpStatus.CREATED)
                                        .body(creada);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (IllegalArgumentException e) {

                        return ResponseEntity
                                        .status(HttpStatus.BAD_REQUEST)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al crear la comunicación");
                }
        }

        /**
         * Crear una comunicación a equipos o categorías con imágenes
         * (hasta 3).
         *
         * POST /api/app/comunicaciones (multipart/form-data)
         *
         * Una parte "datos" con el mismo JSON que
         * {@link ComunicacionRequest} (el texto puede ir vacío si hay
         * imágenes) y de 0 a 3 partes "imagenes". Cada imagen: JPEG o
         * PNG de verdad (se comprueba por su contenido), 8 MB como mucho.
         */
        @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ResponseEntity<?> crearConImagenes(
                        @RequestPart("datos") String datos,
                        @RequestPart(name = "imagenes", required = false) List<MultipartFile> imagenes,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        ComunicacionRequest request;

                        try {
                                request = datos == null || datos.isBlank()
                                                ? null
                                                : MAPPER.readValue(datos, ComunicacionRequest.class);
                        } catch (IOException e) {
                                request = null;
                        }

                        if (request == null) {

                                return ResponseEntity
                                                .status(HttpStatus.BAD_REQUEST)
                                                .body("La parte \"datos\" tiene que ser el JSON de la comunicación");
                        }

                        List<MultipartFile> archivos = imagenes == null ? List.of() : imagenes;

                        if (archivos.size() > ComunicacionService.MAX_IMAGENES) {

                                return ResponseEntity
                                                .status(HttpStatus.BAD_REQUEST)
                                                .body("Una comunicación admite como máximo "
                                                                + ComunicacionService.MAX_IMAGENES
                                                                + " imágenes");
                        }

                        List<byte[]> bytes = new ArrayList<>();

                        for (MultipartFile archivo : archivos) {

                                if (archivo.getSize() > ComunicacionService.MAX_BYTES_IMAGEN) {

                                        return ResponseEntity
                                                        .status(HttpStatus.BAD_REQUEST)
                                                        .body("Cada imagen puede pesar como máximo "
                                                                        + (ComunicacionService.MAX_BYTES_IMAGEN / (1024 * 1024))
                                                                        + " MB");
                                }

                                bytes.add(archivo.getBytes());
                        }

                        Comunicacion comunicacion = new Comunicacion();

                        comunicacion.setTitulo(
                                        request.getTitulo());

                        comunicacion.setContenido(
                                        request.getContenido());

                        Comunicacion creada = comunicacionService.crear(
                                        comunicacion,
                                        request.getEquipoIds(),
                                        request.getCategorias(),
                                        request.getDestinatariosIds(),
                                        usuarioId,
                                        bytes);

                        return ResponseEntity
                                        .status(HttpStatus.CREATED)
                                        .body(creada);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (IllegalArgumentException e) {

                        return ResponseEntity
                                        .status(HttpStatus.BAD_REQUEST)
                                        .body(e.getMessage());

                } catch (IOException e) {

                        return ResponseEntity
                                        .status(HttpStatus.BAD_REQUEST)
                                        .body("No se pudo leer una de las imágenes");

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al crear la comunicación");
                }
        }

        /**
         * Obtener las comunicaciones del usuario autenticado.
         *
         * GET /api/app/comunicaciones
         */
        @GetMapping
        public ResponseEntity<?> obtenerParaUsuario(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        List<ComunicacionResponse> comunicaciones = comunicacionService.listarParaUsuario(
                                        usuarioId);

                        return ResponseEntity.ok(
                                        comunicaciones);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener las comunicaciones");
                }
        }

        /**
         * Conversaciones privadas del usuario autenticado (una
         * entrada por contraparte, con el último mensaje).
         *
         * GET /api/app/comunicaciones/conversaciones
         */
        @GetMapping("/conversaciones")
        public ResponseEntity<?> listarConversaciones(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        List<ComunicacionResponse> conversaciones = comunicacionService
                                        .listarConversacionesParaUsuario(usuarioId);

                        return ResponseEntity.ok(
                                        conversaciones);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener las conversaciones");
                }
        }

        /**
         * Obtener una comunicación concreta.
         *
         * GET /api/app/comunicaciones/{id}
         */
        @GetMapping("/{id}")
        public ResponseEntity<?> obtenerPorId(
                        @PathVariable Long id,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.valueOf(
                                        authentication.getName());

                        Comunicacion comunicacion = comunicacionService.obtenerPorId(
                                        id,
                                        usuarioId);

                        // Un aviso del club (sin autor) lleva "Mutxamel CF", rol CLUB e id de autor 0
                        if (comunicacion.isDelClub()) {

                                java.util.Map<String, Object> aviso = new java.util.LinkedHashMap<>();

                                aviso.put("id", comunicacion.getId());
                                aviso.put("titulo", comunicacion.getTitulo());
                                aviso.put("contenido", comunicacion.getContenido());
                                aviso.put("usuarioAutorId", Comunicacion.ID_CLUB);
                                aviso.put("autorNombre", Comunicacion.NOMBRE_CLUB);
                                aviso.put("autorRol", Comunicacion.ROL_CLUB);
                                aviso.put("delClub", true);
                                aviso.put("fechaCreacion", comunicacion.getFechaCreacion());
                                aviso.put("fechaPublicacion", comunicacion.getFechaPublicacion());
                                aviso.put("activa", comunicacion.getActiva());
                                aviso.put("tipo", comunicacion.getTipo());
                                aviso.put("contraparteId", comunicacion.getContraparteId());
                                aviso.put("imagenes", comunicacion.getImagenes());

                                return ResponseEntity.ok(aviso);
                        }

                        return ResponseEntity.ok(
                                        comunicacion);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no válido");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (IllegalArgumentException e) {

                        return ResponseEntity
                                        .status(HttpStatus.NOT_FOUND)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener la comunicación");
                }
        }

        /**
         * Una imagen de una comunicación (JPEG), solo para quien puede ver
         * la comunicación (sus destinatarios, el autor, coordinación y
         * ADMIN_APP: la misma regla que GET /{id}); para cualquier otro, 404.
         *
         * GET /api/app/comunicaciones/{id}/imagenes/{imagenId}
         * ?ancho=400: una miniatura de ese ancho (se reduce al vuelo; nunca
         * se amplía).
         *
         * Privada (Cache-Control private, 1 día) y con ETag: la imagen de un
         * id no cambia.
         */
        @GetMapping("/{id}/imagenes/{imagenId}")
        public ResponseEntity<?> obtenerImagen(
                        @PathVariable Long id,
                        @PathVariable Long imagenId,
                        @RequestParam(required = false) Integer ancho,
                        @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.valueOf(
                                        authentication.getName());

                        if (ancho != null && ancho < 1) {

                                return ResponseEntity
                                                .status(HttpStatus.BAD_REQUEST)
                                                .body("El ancho no es válido");
                        }

                        ComunicacionImagen imagen = comunicacionService.obtenerImagen(
                                        id,
                                        imagenId,
                                        usuarioId);

                        if (imagen == null) {

                                return ResponseEntity
                                                .status(HttpStatus.NOT_FOUND)
                                                .body("La imagen no existe");
                        }

                        Integer anchoPedido = ancho == null
                                        ? null
                                        : Math.min(ancho, ImageUtils.LADO_MAXIMO_COMUNICACION);

                        String etag = "\"" + imagen.id() + "-" + imagen.tamanoBytes()
                                        + (anchoPedido == null ? "" : "-w" + anchoPedido) + "\"";

                        CacheControl cache = CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate();

                        if (coincideEtag(ifNoneMatch, etag)) {

                                return ResponseEntity
                                                .status(HttpStatus.NOT_MODIFIED)
                                                .eTag(etag)
                                                .cacheControl(cache)
                                                .build();
                        }

                        byte[] bytes = anchoPedido == null
                                        ? imagen.imagen()
                                        : ImageUtils.reducirAAncho(imagen.imagen(), anchoPedido).jpeg();

                        return ResponseEntity
                                        .ok()
                                        .contentType(MediaType.parseMediaType(
                                                        imagen.tipoMime() == null ? "image/jpeg" : imagen.tipoMime()))
                                        .contentLength(bytes.length)
                                        .eTag(etag)
                                        .cacheControl(cache)
                                        .body(bytes);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no válido");

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener la imagen");
                }
        }

        /** If-None-Match puede traer varios ETag, con o sin W/, o "*". */
        private static boolean coincideEtag(String ifNoneMatch, String etag) {

                if (ifNoneMatch == null || ifNoneMatch.isBlank()) {
                        return false;
                }

                for (String candidato : ifNoneMatch.split(",")) {

                        String c = candidato.trim();

                        if (c.startsWith("W/")) {
                                c = c.substring(2);
                        }

                        if (c.equals("*") || c.equals(etag)) {
                                return true;
                        }
                }

                return false;
        }

        /**
         * Eliminar una comunicación.
         *
         * DELETE /api/app/comunicaciones/{id}
         */
        @DeleteMapping("/{id}")
        public ResponseEntity<?> eliminar(
                        @PathVariable Long id,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        comunicacionService.eliminar(
                                        id,
                                        usuarioId);

                        return ResponseEntity.noContent()
                                        .build();

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (IllegalArgumentException e) {

                        return ResponseEntity
                                        .status(HttpStatus.NOT_FOUND)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al eliminar la comunicación");
                }
        }

        /**
         * Obtener las comunicaciones enviadas por el usuario autenticado.
         *
         * GET /api/app/comunicaciones/enviadas
         */
        @GetMapping("/enviadas")
        public ResponseEntity<?> obtenerEnviadas(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(
                                        authentication.getName());

                        List<ComunicacionResponse> comunicaciones = comunicacionService.listarEnviadasParaUsuario(
                                        usuarioId);

                        return ResponseEntity.ok(
                                        comunicaciones);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener las comunicaciones enviadas");
                }
        }

        @GetMapping("/destinatarios")
        public ResponseEntity<?> obtenerDestinatarios(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(authentication.getName());

                        List<DestinatarioComunicacionResponse> destinatarios = comunicacionService
                                        .obtenerDestinatariosDirectos(
                                                        usuarioId);

                        return ResponseEntity.ok(destinatarios);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener los destinatarios");
                }
        }

        /**
         * Página de la conversación privada con otro usuario, más
         * reciente primero por defecto.
         *
         * GET /api/app/comunicaciones/conversacion/{otroUsuarioId}
         * Sin parámetros: últimos 20 mensajes.
         * ?antesId={id}: los mensajes inmediatamente anteriores a ese
         * mensaje (para cargar historial anterior de 20 en 20).
         * ?limite={n}: tamaño de página (por defecto 20, entre 1 y 50).
         */
        @GetMapping("/conversacion/{otroUsuarioId}")
        public ResponseEntity<?> obtenerConversacion(
                        @PathVariable Long otroUsuarioId,
                        @RequestParam(required = false) Long antesId,
                        @RequestParam(required = false) Integer limite,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(authentication.getName());

                        List<MensajeConversacionResponse> mensajes = comunicacionService
                                        .obtenerConversacionPagina(usuarioId, otroUsuarioId, antesId, limite);

                        return ResponseEntity.ok(mensajes);

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (IllegalArgumentException e) {

                        return ResponseEntity
                                        .status(HttpStatus.BAD_REQUEST)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al obtener la conversación");
                }
        }

        /**
         * Marca como leídos todos los mensajes de la conversación
         * privada con otroUsuarioId.
         *
         * PUT /api/app/comunicaciones/conversacion/{otroUsuarioId}/leida
         */
        @PutMapping("/conversacion/{otroUsuarioId}/leida")
        public ResponseEntity<?> marcarConversacionLeida(
                        @PathVariable Long otroUsuarioId,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");
                }

                try {

                        Long usuarioId = Long.parseLong(authentication.getName());

                        comunicacionService.marcarConversacionLeida(usuarioId, otroUsuarioId);

                        return ResponseEntity.noContent().build();

                } catch (NumberFormatException e) {

                        return ResponseEntity
                                        .status(HttpStatus.UNAUTHORIZED)
                                        .body("Usuario no autenticado");

                } catch (SecurityException e) {

                        return ResponseEntity
                                        .status(HttpStatus.FORBIDDEN)
                                        .body(e.getMessage());

                } catch (Exception e) {

                        return ResponseEntity
                                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                        .body("Error al marcar la conversación como leída");
                }
        }
}