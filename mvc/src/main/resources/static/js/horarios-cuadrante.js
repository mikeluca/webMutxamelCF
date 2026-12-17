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

	return { tramosDeBloques, indiceMayor };
})();
