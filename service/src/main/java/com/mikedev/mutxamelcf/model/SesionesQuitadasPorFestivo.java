package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Las sesiones que un periodo festivo ha quitado (borradas o canceladas), con las fechas de cada equipo. */
public record SesionesQuitadasPorFestivo(int borradas, int canceladas, Map<Long, List<LocalDate>> fechasPorEquipo) {

    public static final SesionesQuitadasPorFestivo NINGUNA = new SesionesQuitadasPorFestivo(0, 0, Map.of());
}
