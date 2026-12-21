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
    private String temaArranque;
    private boolean temaArranqueIndicado;
    private Boolean soloTema;
    private boolean soloTemaIndicado;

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

    /** Tema de la pantalla de arranque de la app (un valor de TemaArranque); vacío o null: sin tema. */
    public String getTemaArranque() {
        return temaArranque;
    }

    public void setTemaArranque(String temaArranque) {
        this.temaArranque = temaArranque;
        this.temaArranqueIndicado = true;
    }

    /** True si el JSON traía "temaArranque" (con valor o con null). Si no, al editar se conserva el que tenía (app 1.0.18). */
    public boolean isTemaArranqueIndicado() {
        return temaArranqueIndicado;
    }

    public Boolean getSoloTema() {
        return soloTema;
    }

    public void setSoloTema(Boolean soloTema) {
        this.soloTema = soloTema;
        this.soloTemaIndicado = true;
    }

    /** True si el JSON traía "soloTema". Si no, al editar se conserva el que tenía. */
    public boolean isSoloTemaIndicado() {
        return soloTemaIndicado;
    }
}
