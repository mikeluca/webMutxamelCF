package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Una competición de la LVCA en la que aparece el Mutxamel (la Liga, la "Copa grupo C"...): su nombre (el de la pestaña antigua;
 * en la página nueva de la Copa, "Copa " + el título del grupo),
 * la tabla completa y lo que haría falta crear al importarla.
 *
 * @param jornada         la que dice la web ("Tras la jornada 8") o, si no la da (por ejemplo la Copa antes de empezar: "Aún
 *                        sin partidos"), el máximo de PJ de la tabla; 0 = sin partidos todavía
 * @param posicionNuestra la posición del Mutxamel en la tabla
 * @param clubesACrear    nombres de los equipos de esta tabla que todavía no tienen club en CLUBES_RIVALES (se crean sin
 *                        escudo al confirmar)
 */
public record CompeticionVeteranosPrevia(
        String nombre,
        int jornada,
        int posicionNuestra,
        List<FilaClasificacionVeteranos> tabla,
        List<String> clubesACrear) {
}
