package com.mikedev.mutxamelcf.mvc.controller;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.web.multipart.MultipartFile;

/**
 * Utilidades compartidas por los controladores de administración
 * (
 * validación de imágenes subidas en los formularios).
 */
final class AdminViewSupport {

	private AdminViewSupport() {
	}


	private static final Set<String> TIPOS_IMAGEN_PERMITIDOS = Set.of("image/jpeg", "image/png", "image/webp");

	static final long TAMANO_MAXIMO_FOTO = 5 * 1024 * 1024; // 5 MB

	/** Máximo de la imagen de una noticia (el de Jugadores y Cuerpo técnico es TAMANO_MAXIMO_FOTO). */
	static final long TAMANO_MAXIMO_IMAGEN_NOTICIA = 2 * 1024 * 1024; // 2 MB

	// Valida que el fichero subido sea una imagen de un tipo permitido y no
	// supere el tamaño máximo indicado. Devuelve un mensaje de error o null si
	// es válido.
	static String validarImagen(MultipartFile archivo, long tamanoMaximo) {
		if (archivo.getSize() > tamanoMaximo) {
			return "La imagen excede el tamaño máximo permitido (" + (tamanoMaximo / (1024 * 1024)) + " MB).";
		}
		String contentType = archivo.getContentType();
		if (contentType == null || !TIPOS_IMAGEN_PERMITIDOS.contains(contentType.toLowerCase(Locale.ROOT))) {
			return "El archivo debe ser una imagen JPEG, PNG o WEBP.";
		}
		return null;
	}
}
