/*
 * Lo que comparten los filtros de los listados del panel (Jugadores, Familiares y Pagos): el desplegable de Equipo acotado por la
 * categoría, los filtros en la URL y el texto del contador. Cada página pone lo suyo (qué filas, qué cuenta).
 */
const FiltrosPanel = (() => {

	/**
	 * El desplegable de Equipo solo ofrece los equipos de la categoría elegida; si el equipo elegido no es de esa
	 * categoría, vuelve a "Todos". Las opciones llevan data-categoria.
	 */
	function crearSelectorDeEquipos(selectEquipo, selectCategoria) {
		const opciones = Array.from(selectEquipo.options).filter(o => o.value !== '');
		return {
			sincronizar() {
				const categoria = selectCategoria.value;
				const elegido = selectEquipo.value;
				Array.from(selectEquipo.options).forEach(o => { if (o.value !== '') o.remove(); });
				opciones.filter(o => !categoria || o.dataset.categoria === categoria)
					.forEach(o => selectEquipo.appendChild(o));
				selectEquipo.value = Array.from(selectEquipo.options).some(o => o.value === elegido) ? elegido : '';
			}
		};
	}

	/** "12 jugadores en Alevín B", "1 familiar de jugadores de Alevín B", con "(mostrando N)" si la lista es menor. */
	function textoContador(total, uno, varios, conector, nombre, mostrando) {
		let texto = (total === 1 ? '1 ' + uno : total + ' ' + varios) + ' ' + conector + ' ' + nombre;
		if (mostrando !== undefined && mostrando !== total) texto += ' (mostrando ' + mostrando + ')';
		return texto;
	}

	/** La URL del listado con sus filtros; los vacíos no se escriben. */
	function url(base, filtros) {
		const params = new URLSearchParams();
		Object.entries(filtros).forEach(([clave, valor]) => { if (valor) params.set(clave, valor); });
		const consulta = params.toString();
		return base + (consulta ? '?' + consulta : '');
	}

	/** Minúsculas, sin tildes y con los espacios colapsados (lo mismo que hace el servidor con data-nombre). */
	function normalizar(texto) {
		return (texto || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim().replace(/\s+/g, ' ');
	}

	/** Todas las palabras de la consulta aparecen en el texto, en cualquier orden. Sin consulta, coincide todo. */
	function coincidenTodasLasPalabras(textoNormalizado, consulta) {
		const palabras = normalizar(consulta).split(' ').filter(Boolean);
		return palabras.every(p => textoNormalizado.includes(p));
	}

	/** "1 jugador" / "3 jugadores". */
	function plural(n, uno, varios) {
		return n === 1 ? '1 ' + uno : n + ' ' + varios;
	}

	/**
	 * Guarda los filtros en la URL actual con history.replaceState, sin recargar y conservando el resto de parámetros
	 * (como temporadaId). Los vacíos se quitan.
	 */
	function guardarEnUrl(filtros) {
		const params = new URLSearchParams(window.location.search);
		Object.entries(filtros).forEach(([clave, valor]) => {
			if (valor) params.set(clave, valor); else params.delete(clave);
		});
		const consulta = params.toString();
		history.replaceState(null, '', window.location.pathname + (consulta ? '?' + consulta : ''));
	}

	/** Pone el valor en el desplegable solo si es una de sus opciones. */
	function elegirSiExiste(select, valor) {
		if (valor && Array.from(select.options).some(o => o.value === valor)) select.value = valor;
	}

	return { crearSelectorDeEquipos, textoContador, url, elegirSiExiste, normalizar, coincidenTodasLasPalabras, plural,
		guardarEnUrl };
})();
