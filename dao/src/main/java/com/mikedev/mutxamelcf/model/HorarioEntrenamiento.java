package com.mikedev.mutxamelcf.model;

import java.sql.Timestamp;

public class HorarioEntrenamiento {

    private Long id;
    private Long equipoId;
    private Integer diaSemana;
    private String hora;
    private String horaFin;
    private String lugar;
    private String observaciones;
    private String zona;
    private boolean activo;
    private Long usuarioActualizoId;
    private Timestamp fechaActualizacion;
    private Long temporadaId;

    public HorarioEntrenamiento() {
        super();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    /** La temporada a la que pertenece el horario (HORARIOS_ENTRENAMIENTO.TEMPORADA_ID); nulo si no se ha leído. */
    public Long getTemporadaId() {
        return temporadaId;
    }

    public void setTemporadaId(Long temporadaId) {
        this.temporadaId = temporadaId;
    }

    public Long getEquipoId() {
        return equipoId;
    }

    public void setEquipoId(Long equipoId) {
        this.equipoId = equipoId;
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

    /** Hora de fin "HH:mm"; nula si no se ha indicado (SQL 2026-12-19). */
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

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }

    public Long getUsuarioActualizoId() {
        return usuarioActualizoId;
    }

    public void setUsuarioActualizoId(Long usuarioActualizoId) {
        this.usuarioActualizoId = usuarioActualizoId;
    }

    public Timestamp getFechaActualizacion() {
        return fechaActualizacion;
    }

    public void setFechaActualizacion(Timestamp fechaActualizacion) {
        this.fechaActualizacion = fechaActualizacion;
    }
    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    public String getZona() {
        return zona;
    }

    public void setZona(String zona) {
        this.zona = zona;
    }

}
