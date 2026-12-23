package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/** Alta o edición de un tema de la app (app de ADMIN_APP y panel). */
public class TemaAppRequest {

    private String nombre;
    private String tema;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    /** Un valor de TemaArranque (NAVIDAD…). */
    public String getTema() {
        return tema;
    }

    public void setTema(String tema) {
        this.tema = tema;
    }

    public LocalDate getFechaInicio() {
        return fechaInicio;
    }

    public void setFechaInicio(LocalDate fechaInicio) {
        this.fechaInicio = fechaInicio;
    }

    public LocalDate getFechaFin() {
        return fechaFin;
    }

    public void setFechaFin(LocalDate fechaFin) {
        this.fechaFin = fechaFin;
    }
}
