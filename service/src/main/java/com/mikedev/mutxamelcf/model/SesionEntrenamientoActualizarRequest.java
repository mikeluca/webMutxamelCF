package com.mikedev.mutxamelcf.model;

public class SesionEntrenamientoActualizarRequest {

    private String hora;
    private String horaFin;
    private boolean horaFinIndicada;
    private boolean observacionesIndicadas;

    private String lugar;
    private String observaciones;

    public SesionEntrenamientoActualizarRequest() {
    }

    public String getHora() {
        return hora;
    }

    public void setHora(String hora) {
        this.hora = hora;
    }

    /**
     * Hora de fin "HH:mm". Si el JSON no trae el campo no se toca la que había (las apps 1.0.17 y 1.0.18 no la envían); si
     * llega {@code null} de forma explícita, se borra. Jackson llama al setter solo cuando el campo viene en el JSON.
     */
    public String getHoraFin() {
        return horaFin;
    }

    public void setHoraFin(String horaFin) {
        this.horaFin = horaFin;
        this.horaFinIndicada = true;
    }

    /** True si el JSON traía "horaFin" (con valor o con null). */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isHoraFinIndicada() {
        return horaFinIndicada;
    }

    public String getLugar() {
        return lugar;
    }

    public void setLugar(String lugar) {
        this.lugar = lugar;
    }

    /** Solo para el cuerpo técnico del equipo, coordinación y ADMIN_APP: al resto va siempre a null. */
    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
        this.observacionesIndicadas = true;
    }

    /** True si el JSON traía "observaciones" (con valor o con null): si no viene, se conservan las que había. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isObservacionesIndicadas() {
        return observacionesIndicadas;
    }
}
