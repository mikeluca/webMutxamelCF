package com.mikedev.mutxamelcf.model;

public class HorarioEntrenamientoResponse {

    private Long id;
    private Long equipoId;
    private String equipo;
    private Integer diaSemana;
    private String hora;
    private String horaFin;
    private String lugar;
    private String observaciones;
    private String zona;
    private boolean activo;

    public HorarioEntrenamientoResponse() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getEquipoId() {
        return equipoId;
    }

    public void setEquipoId(Long equipoId) {
        this.equipoId = equipoId;
    }

    public String getEquipo() {
        return equipo;
    }

    public void setEquipo(String equipo) {
        this.equipo = equipo;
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

    /** Hora de fin "HH:mm" (opcional). */
    public String getHoraFin() {
        return horaFin;
    }

    public void setHoraFin(String horaFin) {
        this.horaFin = horaFin;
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
    }

    /** CAMPO_ENTERO, MITAD_1 o MITAD_2; solo con el lugar Els Oms Fútbol, si no null. */
    public String getZona() {
        return zona;
    }

    public void setZona(String zona) {
        this.zona = zona;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }
}
