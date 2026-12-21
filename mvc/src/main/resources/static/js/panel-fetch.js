/*
 * Ayudante comun de las pantallas del panel que envian formularios o archivos con fetch (Jugadores, Cuerpo tecnico,
 * Noticias). Siempre devuelve algo que se puede mostrar: lee la respuesta como texto, intenta interpretarla como JSON y,
 * si el servidor no ha mandado un JSON (413 cortado por el limite de subida, 403 por CSRF, redireccion al login, 5xx,
 * conexion cortada...), construye un mensaje claro segun el estado.
 *
 *   PanelFetch.enviar(url, opciones)  -> Promise<{ ok, status, body, mensaje, sesionCaducada }>   (no rechaza nunca)
 *   PanelFetch.mostrar(elemento, resultado)  -> pinta el mensaje de error (con "Recargar" si la sesion ha caducado)
 *   PanelFetch.validarImagen(input)  -> null si vale; si no, el texto del problema (tipo o peso)
 *   PanelFetch.prepararImagen(input) -> Promise<{ error, aviso }>; reduce en el navegador una imagen que pasa del maximo
 */
(function (global) {
	'use strict';

	var TIPOS = ['image/jpeg', 'image/png', 'image/webp'];

	var TEXTO_SESION_CADUCADA =
		'La sesi\u00f3n ha caducado o se ha abierto en otra pesta\u00f1a. Recarga la p\u00e1gina (F5) y vuelve a intentarlo.';

	function mensajeSegunEstado(status, redirigida) {
		if (redirigida || status === 401) return 'La sesi\u00f3n ha caducado. Recarga la p\u00e1gina.';
		if (status === 413) return 'La imagen pesa demasiado.';
		if (status === 403) return TEXTO_SESION_CADUCADA;
		if (status >= 500) return 'Error del servidor. Int\u00e9ntalo de nuevo.';
		return 'No se ha podido completar la acci\u00f3n (' + status + ').';
	}

	function csrf() {
		var campo = document.querySelector('input[name="_csrf"]');
		return campo ? campo.value : '';
	}

	function enviar(url, opciones) {
		opciones = opciones || {};
		var cabeceras = Object.assign({ 'X-CSRF-TOKEN': csrf(), 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json' },
			opciones.headers || {});
		var llamada = Object.assign({ method: 'POST' }, opciones, { headers: cabeceras });

		return fetch(url, llamada).then(function (respuesta) {
			return respuesta.text().then(function (texto) {
				var cuerpo = null;
				try { cuerpo = texto ? JSON.parse(texto) : null; } catch (e) { cuerpo = null; }

				var redirigida = respuesta.redirected || (respuesta.url || '').indexOf('/login') !== -1;
				var caducada = !!(cuerpo && cuerpo.sesionCaducada) || redirigida || respuesta.status === 401
					|| (respuesta.status === 403 && !cuerpo);
				var ok = respuesta.ok && !redirigida && cuerpo !== null;
				var mensaje = ok ? (cuerpo.mensaje || '')
					: ((cuerpo && (cuerpo.error || cuerpo.mensaje)) || mensajeSegunEstado(respuesta.status, redirigida));

				return { ok: ok, status: respuesta.status, body: cuerpo || {}, mensaje: mensaje, sesionCaducada: caducada };
			});
		}).catch(function () {
			return {
				ok: false, status: 0, body: {}, sesionCaducada: false,
				mensaje: 'No se ha podido enviar. Comprueba la conexi\u00f3n o que la imagen no sea demasiado grande.'
			};
		});
	}

	/** Pinta un error en el sitio que ya usa la pantalla (mensajeModal, alerta...). */
	function mostrar(elemento, resultado) {
		elemento.className = 'alert alert-danger';
		elemento.textContent = resultado.mensaje || 'Error desconocido';
		anadirRecargar(elemento, resultado.sesionCaducada);
		elemento.style.display = 'block';
	}

	/** Si la sesion ha caducado, deja un enlace "Recargar" al final del mensaje que ya tenga el elemento. */
	function anadirRecargar(elemento, sesionCaducada) {
		if (sesionCaducada) {
			var enlace = document.createElement('a');
			enlace.href = '#';
			enlace.className = 'alert-link ms-2';
			enlace.textContent = 'Recargar';
			enlace.addEventListener('click', function (e) { e.preventDefault(); window.location.reload(); });
			elemento.appendChild(enlace);
		}
	}

	function megas(bytes) {
		return (Math.round(bytes / 1048576 * 10) / 10).toString().replace('.', ',');
	}

	function maximoDe(input) {
		var v = parseInt(input.dataset.maxBytes, 10);
		return isNaN(v) ? 0 : v;
	}

	function validarImagen(input) {
		var archivo = input.files && input.files[0];
		if (!archivo) return null;

		if (TIPOS.indexOf(archivo.type) === -1) return 'Usa una foto JPEG, PNG o WEBP.';

		var maximo = maximoDe(input);
		if (maximo && archivo.size > maximo) {
			return 'La foto pesa ' + megas(archivo.size) + ' MB; el m\u00e1ximo es ' + megas(maximo) + ' MB.';
		}

		return null;
	}

	function aCanvas(archivo, ladoMayor) {
		return new Promise(function (resolver, rechazar) {
			var url = URL.createObjectURL(archivo);
			var imagen = new Image();
			imagen.onload = function () {
				var escala = Math.min(1, ladoMayor / Math.max(imagen.width, imagen.height));
				var lienzo = document.createElement('canvas');
				lienzo.width = Math.max(1, Math.round(imagen.width * escala));
				lienzo.height = Math.max(1, Math.round(imagen.height * escala));
				var c = lienzo.getContext('2d');
				c.fillStyle = '#fff';
				c.fillRect(0, 0, lienzo.width, lienzo.height);
				c.drawImage(imagen, 0, 0, lienzo.width, lienzo.height);
				URL.revokeObjectURL(url);
				resolver(lienzo);
			};
			imagen.onerror = function () { URL.revokeObjectURL(url); rechazar(new Error('imagen')); };
			imagen.src = url;
		});
	}

	function aBlob(lienzo, calidad) {
		return new Promise(function (resolver) { lienzo.toBlob(resolver, 'image/jpeg', calidad); });
	}

	/**
	 * Valida la foto elegida. Si el tipo vale pero pesa mas que el maximo, la reduce en el navegador (lado mayor 1600 px,
	 * JPEG con calidad 0,85 y, si hace falta, menos lado) y la deja en el input. Sin librerias.
	 */
	function prepararImagen(input) {
		var archivo = input.files && input.files[0];
		if (!archivo) return Promise.resolve({ error: null, aviso: null });

		if (TIPOS.indexOf(archivo.type) === -1) return Promise.resolve({ error: 'Usa una foto JPEG, PNG o WEBP.', aviso: null });

		var maximo = maximoDe(input);
		if (!maximo || archivo.size <= maximo) return Promise.resolve({ error: null, aviso: null });

		var error = validarImagen(input);
		var lados = [1600, 1280, 1024, 800];

		function intento(i) {
			if (i >= lados.length) return Promise.resolve({ error: error, aviso: null });

			return aCanvas(archivo, lados[i]).then(function (lienzo) { return aBlob(lienzo, 0.85); }).then(function (blob) {
				if (!blob || blob.size > maximo) return intento(i + 1);

				var nombre = archivo.name.replace(/\.[^.]+$/, '') + '.jpg';
				var reducido = new File([blob], nombre, { type: 'image/jpeg' });
				var lista = new DataTransfer();
				lista.items.add(reducido);
				input.files = lista.files;

				return { error: null, aviso: 'La foto se ha reducido para subirla.' };
			});
		}

		return intento(0).catch(function () { return { error: error, aviso: null }; });
	}

	/** Como enviar, pero con la forma {status, body} que ya usan las acciones de las tablas (body.error siempre trae un texto). */
	function enviarEstado(url, opciones) {
		return enviar(url, opciones).then(function (r) {
			var body = r.body || {};
			if (!r.ok && !body.error) body.error = r.mensaje;
			if (r.sesionCaducada) body.sesionCaducada = true;
			return { status: r.ok ? r.status : (r.status === 200 ? 500 : r.status), body: body };
		});
	}

	global.PanelFetch = {
		enviar: enviar,
		enviarEstado: enviarEstado,
		mostrar: mostrar,
		anadirRecargar: anadirRecargar,
		validarImagen: validarImagen,
		prepararImagen: prepararImagen,
		mensajeSegunEstado: mensajeSegunEstado
	};
})(window);
