package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Alta o edición de un periodo festivo (app y panel). {@code temporadaId} vacío: la temporada activa. */
public class PeriodoFestivoRequest {

    private String nombre;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Boolean todoElClub;
    private List<String> categorias = new ArrayList<>();
    private Long temporadaId;

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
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

    /** Sin indicar, se entiende que afecta a todo el club. */
    public Boolean getTodoElClub() {
        return todoElClub;
    }

    public void setTodoElClub(Boolean todoElClub) {
        this.todoElClub = todoElClub;
    }

    public List<String> getCategorias() {
        return categorias;
    }

    public void setCategorias(List<String> categorias) {
        this.categorias = categorias == null ? new ArrayList<>() : categorias;
    }

    public Long getTemporadaId() {
        return temporadaId;
    }

    public void setTemporadaId(Long temporadaId) {
        this.temporadaId = temporadaId;
    }
}
