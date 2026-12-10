package com.mikedev.mutxamelcf.model;

import java.util.List;

/**
 * Respuesta combinada del calendario de un equipo: sesiones de
 * entrenamiento y partidos dentro de un mismo rango de fechas, para
 * que la app pueda pintar un mes completo con una sola llamada.
 */
public class CalendarioResponse {

    private List<SesionEntrenamientoResponse> sesiones;
    private List<PartidoDTO> partidos;

    /** Los festivos del equipo que tocan el rango (nombre y fechas), para pintarlos. */
    private List<FestivoEnRango> festivos = new java.util.ArrayList<>();

    /** true si quien pregunta puede crear, editar y borrar el horario semanal (coordinador o ADMIN_APP). */
    private boolean puedeGestionarHorario;

    public CalendarioResponse() {
    }

    public CalendarioResponse(List<SesionEntrenamientoResponse> sesiones, List<PartidoDTO> partidos) {
        this.sesiones = sesiones;
        this.partidos = partidos;
    }

    public List<FestivoEnRango> getFestivos() {
        return festivos;
    }

    public void setFestivos(List<FestivoEnRango> festivos) {
        this.festivos = festivos == null ? new java.util.ArrayList<>() : festivos;
    }

    public boolean isPuedeGestionarHorario() {
        return puedeGestionarHorario;
    }

    public void setPuedeGestionarHorario(boolean puedeGestionarHorario) {
        this.puedeGestionarHorario = puedeGestionarHorario;
    }

    public List<SesionEntrenamientoResponse> getSesiones() {
        return sesiones;
    }

    public void setSesiones(List<SesionEntrenamientoResponse> sesiones) {
        this.sesiones = sesiones;
    }

    public List<PartidoDTO> getPartidos() {
        return partidos;
    }

    public void setPartidos(List<PartidoDTO> partidos) {
        this.partidos = partidos;
    }
}
