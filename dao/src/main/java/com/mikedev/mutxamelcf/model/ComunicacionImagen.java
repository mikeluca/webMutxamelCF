package com.mikedev.mutxamelcf.model;

/** Una imagen de una comunicación, con sus bytes (JPEG ya procesado). */
public record ComunicacionImagen(Long id, Long comunicacionId, int orden, byte[] imagen, String tipoMime, int ancho,
        int alto, int tamanoBytes) {
}
