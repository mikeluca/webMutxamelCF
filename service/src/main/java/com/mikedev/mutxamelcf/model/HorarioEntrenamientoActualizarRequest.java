package com.mikedev.mutxamelcf.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class HorarioEntrenamientoActualizarRequest {

    @NotNull(message = "El día de la semana es obligatorio")
    @Min(value = 1, message = "El día de la semana debe estar entre 1 (lunes) y 7 (domingo)")
    @Max(value = 7, message = "El día de la semana debe estar entre 1 (lunes) y 7 (domingo)")
    private Integer diaSemana;

    @NotBlank(message = "La hora es obligatoria")
    private String hora;
    private String horaFin;
    private boolean horaFinIndicada;
    private boolean observacionesIndicadas;
    private boolean zonaIndicada;

    private String lugar;
    private String observaciones;
    private String zona;

    /*
     * Boolean (no boolean primitivo) a propósito: se exige que el cliente
     * mande explícitamente el estado deseado, para no desactivar un
     * horario por accidente si el campo se omitiera del JSON.
     */
    @NotNull(message = "El campo activo es obligatorio")
    private Boolean activo;

    public HorarioEntrenamientoActualizarRequest() {
    }

    public Integer getDiaSemana() {
        return diaSemana;
    }

    public void setDiaSemana(Integer diaSemana) {
        this.diaSemana = diaSemana;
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

    public String getZona() {
        return zona;
    }

    public void setZona(String zona) {
        this.zona = zona;
        this.zonaIndicada = true;
    }

    /** True si el JSON traía "zona" (con valor o con null): si no viene, se conserva la que había. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isZonaIndicada() {
        return zonaIndicada;
    }

    public Boolean getActivo() {
        return activo;
    }

    public void setActivo(Boolean activo) {
        this.activo = activo;
    }
}
