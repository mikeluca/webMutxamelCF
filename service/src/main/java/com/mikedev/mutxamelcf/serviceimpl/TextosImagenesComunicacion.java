package com.mikedev.mutxamelcf.serviceimpl;

import com.mikedev.mutxamelcf.model.IdiomaApp;

/**
 * El texto de la notificación de una comunicación que lleva imágenes cuando el texto propio está vacío o es muy corto:
 * "📷 Imagen" o "📷 3 imágenes", en el idioma de quien la recibe. El push no lleva la imagen (es privada).
 */
final class TextosImagenesComunicacion {

    /** Con menos letras que esto (sin contar espacios) el texto no dice nada y se sustituye por el de la imagen. */
    static final int LONGITUD_MINIMA = 4;

    private TextosImagenesComunicacion() {
    }

    /** true si el texto no sirve como cuerpo de la notificación (vacío o de una o dos palabras muy cortas). */
    static boolean esMuyCorto(String contenido) {
        return contenido == null || contenido.trim().length() < LONGITUD_MINIMA;
    }

    static String texto(String idioma, int numImagenes) {

        String normalizado = IdiomaApp.normalizar(idioma);

        if (numImagenes <= 1) {
            return switch (normalizado) {
                case IdiomaApp.CA -> "📷 Imatge";
                case IdiomaApp.EN -> "📷 Image";
                default -> "📷 Imagen";
            };
        }

        return switch (normalizado) {
            case IdiomaApp.CA -> "📷 " + numImagenes + " imatges";
            case IdiomaApp.EN -> "📷 " + numImagenes + " images";
            default -> "📷 " + numImagenes + " imágenes";
        };
    }
}
