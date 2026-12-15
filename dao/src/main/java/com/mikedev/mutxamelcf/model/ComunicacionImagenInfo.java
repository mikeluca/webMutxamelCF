package com.mikedev.mutxamelcf.model;

/** Los datos de una imagen de una comunicación que ve la app (sin los bytes): se pide aparte por su id. */
public record ComunicacionImagenInfo(Long id, int orden, int ancho, int alto) {
}
