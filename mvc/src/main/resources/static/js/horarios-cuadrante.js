/**
 * Cuadrante de horarios: bloques por tramos. En cada momento un bloque ocupa el ancho libre de su sub-columna: solo, todo
 * el ancho; con otros dos, un tercio; y el ancho cambia a lo largo del bloque cuando cambia con quién coincide.
 *
 * tramosDeBloques(bloques): bloques = [{id, inicio, fin, todoAncho?}] en minutos y EN EL ORDEN FIJO (hora de inicio y,
 * a igual hora, orden del club): ese orden decide quién va a la izquierda en todos los tramos. Devuelve un objeto
 * {id: [{inicio, fin, izquierda, ancho}]} con izquierda y ancho en fracción (0-1) de la sub-columna, con los tramos
 * seguidos del mismo ancho y posición ya juntados. Dos bloques que se tocan (uno acaba cuando empieza el otro) no coinciden.
 * Un bloque con todoAncho (Campo entero) cuenta como activo en sus tramos pero siempre va a todo el ancho.
 */
const HorariosCuadrante = (function () {
	'use strict';

	const IGUAL = (a, b) => Math.abs(a - b) < 1e-9;

	function tramosDeBloques(bloques) {
		const resultado = {};
		bloques.forEach(b => { resultado[b.id] = []; });

		const puntos = Array.from(new Set(bloques.flatMap(b => [b.inicio, b.fin]))).sort((p, q) => p - q);

		for (let i = 0; i + 1 < puntos.length; i++) {
			const a = puntos[i], z = puntos[i + 1];
			const activos = bloques.filter(b => b.inicio < z && b.fin > a);
			const n = activos.length;

			activos.forEach((b, k) => {
				const izquierda = b.todoAncho ? 0 : k / n;
				const ancho = b.todoAncho ? 1 : 1 / n;
				const lista = resultado[b.id];
				const ultimo = lista[lista.length - 1];

				if (ultimo && ultimo.fin === a && IGUAL(ultimo.izquierda, izquierda) && IGUAL(ultimo.ancho, ancho)) {
					ultimo.fin = z;
				} else {
					lista.push({ inicio: a, fin: z, izquierda, ancho });
				}
			});
		}

		return resultado;
	}

	/** El índice del rectángulo más grande (más alto por más ancho); el primero si empatan. */
	function indiceMayor(rectangulos) {
		let mejor = 0;
		rectangulos.forEach((r, i) => {
			if ((r.fin - r.inicio) * r.ancho > (rectangulos[mejor].fin - rectangulos[mejor].inicio) * rectangulos[mejor].ancho) mejor = i;
		});
		return mejor;
	}

	// ---- Presentación: abreviaturas, tamaño del texto, duración y recorte del día (funciones puras) ----

	/** Duración normal de un entrenamiento (minutos): solo se rotula la que sea distinta. */
	const DURACION_NORMAL = 90;
	const DURACION_SIN_FIN = DURACION_NORMAL;

	/** Abreviatura por categoría (el nombre del equipo empieza por ella). Primer Equipo antes que nada más. */
	const ABREVIATURAS = [
		['Primer Equipo', '1.er Eq.'],
		['Prebenjamín', 'Prebenj.'],
		['Benjamín', 'Benj.'],
		['Alevín', 'Alev.'],
		['Infantil', 'Inf.'],
		['Cadete', 'Cad.'],
		['Juvenil', 'Juv.'],
		['Filial', 'Filial'],
		['Escuelita', 'Esc.'],
		['Veteranos', 'Vet.']
	];

	/** Anchos (px) a partir de los cuales se pone el nombre completo o el abreviado, y alto mínimo para dos líneas. */
	const ANCHO_COMPLETO = 110, ANCHO_ABREVIADO = 60, ALTO_DOS_LINEAS = 36;

	const sinTildes = t => String(t == null ? '' : t).normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

	/** La letra del equipo: la última palabra si es una sola letra, o una letra entre comillas ('Juvenil "B"'). '' si no tiene. */
	function letraEquipo(nombre) {
		const palabras = String(nombre == null ? '' : nombre).trim().split(/\s+/).filter(Boolean);
		if (palabras.length < 2) return '';
		const ultima = palabras[palabras.length - 1].replace(/^["'“”‘’«»]+|["'“”‘’«»]+$/g, '');
		return /^\p{L}$/u.test(ultima) ? ultima.toUpperCase() : '';
	}

	/** Solo la abreviatura de la categoría del equipo ("Benj.", "1.er Eq."), sin la letra. */
	function abreviaturaCategoria(nombre) {
		const n = sinTildes(String(nombre == null ? '' : nombre).trim());
		const hallada = ABREVIATURAS.find(par => n === sinTildes(par[0]) || n.startsWith(sinTildes(par[0]) + ' '));
		if (hallada) return hallada[1];
		const primera = String(nombre == null ? '' : nombre).trim().split(/\s+/)[0] || '';
		return primera.length <= 5 ? primera : primera.slice(0, 5) + '.';
	}

	/** Nombre abreviado: "Benj. A", "Juv. B", "1.er Eq.", "Filial". */
	function abreviarEquipo(nombre) {
		const letra = letraEquipo(nombre);
		return abreviaturaCategoria(nombre) + (letra ? ' ' + letra : '');
	}

	/** Lo que se pinta en un bloque de ese tamaño real en px: 'completo', 'abreviado' o 'letra', y si cabe una sola línea. */
	function nivelTexto(ancho, alto) {
		const modo = ancho >= ANCHO_COMPLETO ? 'completo' : ancho >= ANCHO_ABREVIADO ? 'abreviado' : 'letra';
		return { modo, unaLinea: alto < ALTO_DOS_LINEAS };
	}

	/** Etiqueta de duración solo si no es la normal: "1 h", "2 h", "45 min", "1 h 15"; "sin fin" sin hora de fin; '' si es la normal. */
	function etiquetaDuracion(minutos, conFin) {
		if (!conFin) return 'sin fin';
		if (minutos <= 0 || minutos === DURACION_NORMAL) return '';
		const h = Math.floor(minutos / 60), m = minutos % 60;
		return h === 0 ? m + ' min' : m === 0 ? h + ' h' : h + ' h ' + m;
	}

	/**
	 * Recorte del día: de la hora en punto anterior al primer inicio a la hora en punto siguiente al último fin.
	 * horarios = [{inicio, fin}] en minutos (fin ya con la duración por defecto si no tiene). Sin horarios, de 15:00 a 23:00.
	 */
	function recorteDia(horarios, porDefecto) {
		const pd = porDefecto || { inicio: 15 * 60, fin: 23 * 60 };
		if (!horarios.length) return { inicio: pd.inicio, fin: pd.fin };
		const inicio = Math.floor(Math.min.apply(null, horarios.map(h => h.inicio)) / 60) * 60;
		let fin = Math.ceil(Math.max.apply(null, horarios.map(h => h.fin)) / 60) * 60;
		if (fin <= inicio) fin = inicio + 60;
		return { inicio, fin };
	}


	return { tramosDeBloques, indiceMayor, DURACION_NORMAL, DURACION_SIN_FIN, ABREVIATURAS, letraEquipo, abreviaturaCategoria, abreviarEquipo, nivelTexto, etiquetaDuracion, recorteDia };
})();
