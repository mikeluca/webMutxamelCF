package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * El borrador frente a lo publicado, agrupado por equipo (vista previa de «Cargar en la app»). {@code conflictos} son
 * los cambios cuyo horario publicado se tocó desde la app después de copiarlo al borrador.
 */
public record ComparacionBorrador(Long temporadaId, boolean hayBorrador, boolean borradorDeOtraTemporada, int nuevos,
        int modificados, int borrados, int conflictos, List<CambiosDeEquipo> equipos, List<CambioHorario> creadosEnApp) {

    public int cambios() {
        return nuevos + modificados + borrados;
    }

    public int equiposAfectados() {
        return equipos.size();
    }

    public boolean hayCambios() {
        return cambios() > 0;
    }

    public boolean hayConflictos() {
        return conflictos > 0;
    }
}
