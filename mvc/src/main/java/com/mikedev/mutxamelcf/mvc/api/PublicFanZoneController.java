package com.mikedev.mutxamelcf.mvc.api;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.PostConstruct;

/**
 * La canción del club para la Fan Zone de la app (docs/api-public-fanzone.md), sin sesión. El audio y la letra viven en
 * static/media/; sus datos se leen una vez al arrancar, no en cada petición.
 */
@RestController
@RequestMapping("/api/public/fanzone")
public class PublicFanZoneController {

    private static final Logger logger = LoggerFactory.getLogger(PublicFanZoneController.class);

    /** Dónde se sirve el audio (ver AppMvcConfig: /media/** apunta a static/media/). */
    static final String RUTA_PUBLICA_AUDIO = "/media/cancion-club.mp3";

    private final ResourceLoader resourceLoader;
    private final String titulo;
    private final String autor;
    private final String spotify;
    private final String youtube;
    private final String ubicacionAudio;
    private final String ubicacionLetra;

    /** El cuerpo ya construido; null si no hay audio (404). */
    private Map<String, Object> cancion;

    public PublicFanZoneController(ResourceLoader resourceLoader,
            @Value("${fanzone.cancion.titulo:Canción del Mutxamel CF}") String titulo,
            @Value("${fanzone.cancion.autor:}") String autor,
            @Value("${fanzone.cancion.spotify:}") String spotify,
            @Value("${fanzone.cancion.youtube:}") String youtube,
            @Value("${fanzone.cancion.ruta-audio:classpath:/static/media/cancion-club.mp3}") String ubicacionAudio,
            @Value("${fanzone.cancion.ruta-letra:classpath:/static/media/cancion-club-letra.txt}") String ubicacionLetra) {
        this.resourceLoader = resourceLoader;
        this.titulo = titulo;
        this.autor = autor;
        this.spotify = spotify;
        this.youtube = youtube;
        this.ubicacionAudio = ubicacionAudio;
        this.ubicacionLetra = ubicacionLetra;
    }

    @PostConstruct
    void cargar() {
        Resource audio = resourceLoader.getResource(ubicacionAudio);

        if (!audio.exists()) {
            logger.warn("Fan Zone: no hay audio en {}; GET /api/public/fanzone/cancion responderá 404", ubicacionAudio);
            cancion = null;
            return;
        }

        String version;

        try {
            version = versionDe(audio);
        } catch (IOException | NoSuchAlgorithmException e) {
            logger.warn("Fan Zone: no se ha podido leer el audio {}: {}", ubicacionAudio, e.getMessage());
            cancion = null;
            return;
        }

        Map<String, Object> cuerpo = new LinkedHashMap<>();

        cuerpo.put("titulo", titulo.trim());
        poner(cuerpo, "autor", autor);
        cuerpo.put("audioUrl", RUTA_PUBLICA_AUDIO + "?v=" + version);
        poner(cuerpo, "spotifyUrl", spotify);
        poner(cuerpo, "youtubeUrl", youtube);
        poner(cuerpo, "letra", leerLetra());

        cancion = Map.copyOf(cuerpo);
    }

    /** GET /api/public/fanzone/cancion: 200 con la canción o 404 si el club aún no ha subido el audio. */
    @GetMapping("/cancion")
    public ResponseEntity<Map<String, Object>> cancion() {
        if (cancion == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic()).body(cancion);
    }

    private static void poner(Map<String, Object> cuerpo, String clave, String valor) {
        if (valor != null && !valor.isBlank()) {
            cuerpo.put(clave, valor.trim());
        }
    }

    /** Un hash corto del contenido: si se sustituye el audio, la dirección cambia y la app no usa una copia vieja. */
    private static String versionDe(Resource audio) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");

        try (InputStream in = audio.getInputStream()) {
            byte[] buffer = new byte[8192];
            int leidos;

            while ((leidos = in.read(buffer)) != -1) {
                digest.update(buffer, 0, leidos);
            }
        }

        return HexFormat.of().formatHex(digest.digest()).substring(0, 10);
    }

    /** La letra, solo si el fichero existe y no está vacío; las líneas en blanco separan estrofas. */
    private String leerLetra() {
        Resource letra = resourceLoader.getResource(ubicacionLetra);

        if (!letra.exists()) {
            return null;
        }

        try (InputStream in = letra.getInputStream()) {
            String texto = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").strip();

            // Sin la marca de orden de bytes de algunos editores de Windows.
            return texto.startsWith("﻿") ? texto.substring(1).strip() : texto;
        } catch (IOException e) {
            logger.warn("Fan Zone: no se ha podido leer la letra {}: {}", ubicacionLetra, e.getMessage());
            return null;
        }
    }
}
