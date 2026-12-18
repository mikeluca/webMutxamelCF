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

	// ---- Presentación: códigos cortos, tamaño del texto, duración y recorte del día (funciones puras) ----

	/** Duración normal de un entrenamiento (minutos): solo se rotula la que sea distinta. */
	const DURACION_NORMAL = 90;
	const DURACION_SIN_FIN = DURACION_NORMAL;

	/** Código corto por categoría (el nombre del equipo empieza por ella). Prebenjamín antes que Benjamín. */
	const CODIGOS = [
		['Prebenjamín', 'PreB'],
		['Benjamín', 'B'],
		['Alevín', 'A'],
		['Infantil', 'I'],
		['Cadete', 'C'],
		['Juvenil', 'J'],
		['Filial', 'Filial'],
		['Primer Equipo', '1er Equipo'],
		['Escuelita', 'Esc'],
		['Veteranos', 'Vet']
	];

	/** Alto (px) a partir del cual caben dos líneas (nombre y franja). */
	const ALTO_DOS_LINEAS = 36;

	const sinTildes = t => String(t == null ? '' : t).normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

	/** La letra del equipo: la última palabra si es una sola letra, o una letra entre comillas ('Juvenil "B"'). '' si no tiene. */
	function letraEquipo(nombre) {
		const palabras = String(nombre == null ? '' : nombre).trim().split(/\s+/).filter(Boolean);
		if (palabras.length < 2) return '';
		const ultima = palabras[palabras.length - 1].replace(/^["'“”‘’«»]+|["'“”‘’«»]+$/g, '');
		return /^\p{L}$/u.test(ultima) ? ultima.toUpperCase() : '';
	}

	/**
	 * Código corto del equipo para los bloques estrechos: "PreB-A", "B-A", "A-C", "J-B", "Filial", "1er Equipo", "Vet".
	 * La categoría se reconoce por el principio del nombre, sin mayúsculas ni tildes; si no está en la tabla, sus 4 primeras
	 * letras ("Femenino A" -> "Feme-A"). Sin letra, solo el código de la categoría ("Prebenjamín" -> "PreB").
	 */
	function codigoEquipo(nombre) {
		const original = String(nombre == null ? '' : nombre).trim();
		const n = sinTildes(original);
		const letra = letraEquipo(original);
		const hallada = CODIGOS.find(par => n === sinTildes(par[0]) || n.startsWith(sinTildes(par[0]) + ' '));
		const base = hallada ? hallada[1] : (original.split(/\s+/)[0] || '').slice(0, 4);
		return base + (letra ? '-' + letra : '');
	}

	/** Solo decide si hay altura para dos líneas (nombre y franja debajo); el ancho se mide al pintar. */
	function nivelTexto(alto) {
		return { unaLinea: alto < ALTO_DOS_LINEAS };
	}

	/** Nombre completo si cabe (medido al pintar); si no, el código corto. */
	function textoQueCabe(nombre, codigo, cabeNombre) {
		return cabeNombre ? { modo: 'completo', texto: nombre } : { modo: 'codigo', texto: codigo };
	}

	/** La franja completa si cabe; si no, solo la hora de inicio si cabe; si no, nada. */
	function franjaQueCabe(franja, hora, cabeFranja, cabeHora) {
		return cabeFranja ? franja : cabeHora ? hora : '';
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

	// ---- Bloque Partidos en casa (funciones puras) ----

	/** Duración normal de un partido (minutos): F-11 = 2 h; F-8 y F-5 = 1 h. */
	const DURACION_F11 = 120;
	const DURACION_F8 = 60;

	function duracionPartido(columna) {
		return columna === 'F11' ? DURACION_F11 : DURACION_F8;
	}

	/**
	 * Hasta qué hora llega cada partido de UN día en UN mismo espacio: los de Els Oms (F-11 y F-8 juntos, es un solo campo) o los de
	 * una columna de Sala, Hogar u Otros. partidos = [{id, inicio, columna}] (inicio en minutos).
	 * Cada partido llega hasta la hora de inicio del siguiente (el que empieza después; los que empiezan a la vez no cuentan):
	 * si empieza antes de que acabe la duración normal, se acorta; si empieza más tarde, se alarga hasta él. El último usa su
	 * duración normal. Devuelve {id: fin} en minutos.
	 */
	function finPartidos(partidos) {
		const fines = {};
		partidos.forEach(p => {
			const siguientes = partidos.filter(q => q.inicio > p.inicio).map(q => q.inicio);
			fines[p.id] = siguientes.length ? Math.min.apply(null, siguientes) : p.inicio + duracionPartido(p.columna);
		});
		return fines;
	}

	/**
	 * Avisos del campo de Els Oms de UN día. El campo es uno: F-11 (campo entero) y F-8 (media pista) se tienen en cuenta entre sí.
	 * partidos = [{id, inicio, columna, equipo}] (los de Els Oms de ese día, F-11 y F-8 juntos). Devuelve {id: [textos]} solo con los
	 * partidos que tienen aviso:
	 *  - un F-11 y otro partido de Els Oms empiezan a la misma hora (los dos llevan el aviso);
	 *  - tres o más F-8 empiezan a la misma hora;
	 *  - el partido queda más corto que su duración normal porque el siguiente de Els Oms empieza antes.
	 * Solo avisa: no bloquea nada (los partidos vienen de la Federación).
	 */
	function avisosCampo(partidos) {
		const fines = finPartidos(partidos);
		const hora = m => dos(Math.floor(m / 60)) + ':' + dos(m % 60);
		const avisos = {};
		const poner = (id, texto) => { (avisos[id] = avisos[id] || []).push(texto); };
		partidos.forEach(p => {
			partidos.filter(q => q.id !== p.id && q.inicio === p.inicio).forEach(q => {
				if (p.columna === 'F11' || q.columna === 'F11') poner(p.id, 'Coincide con ' + q.equipo + ' a las ' + hora(q.inicio) + ': el F-11 ocupa el campo entero.');
			});
			if (p.columna === 'F8' && partidos.filter(q => q.columna === 'F8' && q.inicio === p.inicio).length >= 3) poner(p.id, 'Hay más de dos partidos de F-8 a la vez.');
			if (fines[p.id] < p.inicio + duracionPartido(p.columna)) {
				const siguiente = partidos.find(q => q.inicio === fines[p.id]);
				poner(p.id, 'Solo ' + (fines[p.id] - p.inicio) + ' min hasta ' + siguiente.equipo + ' a las ' + hora(siguiente.inicio) + '.');
			}
		});
		return avisos;
	}

	/** Los días (1 = lunes ... 7 = domingo) del bloque de partidos, en su orden: viernes y lunes solo si ese día hay partido. */
	function diasPartidos(partidos) {
		const hay = d => partidos.some(p => p.diaSemana === d);
		return [5].filter(hay).concat([6, 7], [1].filter(hay));
	}

	const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
	const DIAS_CORTOS = ['dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb'];

	function fechaUtc(iso) {
		const p = String(iso).split('-');
		return new Date(Date.UTC(parseInt(p[0], 10), parseInt(p[1], 10) - 1, parseInt(p[2], 10)));
	}

	const dos = n => String(n).padStart(2, '0');

	/**
	 * Los textos del fin de semana que empieza ese viernes (ISO): cabecera = "fin de semana del 19 al 22 de diciembre"
	 * (del viernes al lunes; con otro mes, "del 30 de enero al 2 de febrero") y selector = "sáb 19/12 – dom 20/12".
	 */
	function etiquetasFinDeSemana(viernesIso) {
		const v = fechaUtc(viernesIso);
		const dia = k => new Date(v.getTime() + k * 86400000);
		const l = dia(3), s = dia(1), d = dia(2);
		const mismoMes = v.getUTCMonth() === l.getUTCMonth();
		const cabecera = 'fin de semana del ' + v.getUTCDate() + (mismoMes ? '' : ' de ' + MESES[v.getUTCMonth()]) + ' al ' + l.getUTCDate() + ' de ' + MESES[l.getUTCMonth()];
		const corto = (f, n) => DIAS_CORTOS[f.getUTCDay()] + ' ' + dos(f.getUTCDate()) + '/' + dos(f.getUTCMonth() + 1);
		return { cabecera, selector: corto(s) + ' – ' + corto(d) };
	}


	/** Medidas de la hoja A4 apaisada a 96 ppp con márgenes de 8 mm: alto útil (px), título, cabeceras de día/zona y reserva. */
	const IMPRESION = { alto: 733, titulo: 28, cabeceras: 52, reserva: 6 };

	/** Alto de cada fila de 15 minutos para que el día recortado entero (filas) quepa en el alto útil de la hoja. */
	function alturaFila(filas, medidas) {
		const m = Object.assign({}, IMPRESION, medidas || {});
		if (filas <= 0) return 0;
		return Math.floor((m.alto - m.titulo - m.cabeceras - m.reserva) / filas * 100) / 100;
	}

	return { tramosDeBloques, indiceMayor, DURACION_NORMAL, DURACION_SIN_FIN, CODIGOS, letraEquipo, codigoEquipo, nivelTexto, textoQueCabe, franjaQueCabe, etiquetaDuracion, recorteDia, IMPRESION, alturaFila,
		DURACION_F11, DURACION_F8, duracionPartido, finPartidos, avisosCampo, diasPartidos, etiquetasFinDeSemana };
})();
