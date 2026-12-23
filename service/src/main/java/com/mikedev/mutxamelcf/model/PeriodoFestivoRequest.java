package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Alta o edición de un periodo festivo (app y panel). {@code temporadaId} vacío: la temporada activa.
 *
 * {@code temaArranque} y {@code soloTema} ya no son de los festivos (ahora son los Temas de la app): se siguen leyendo
 * solo para rechazar con un 400 a la app 1.0.19 que los envíe con valor; vacíos o falsos no hacen nada.
 */
public class PeriodoFestivoRequest {

    private String nombre;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Boolean todoElClub;
    private List<String> categorias = new ArrayList<>();
    private Long temporadaId;
    private String temaArranque;
    private Boolean soloTema;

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

    /** Compatibilidad con la app 1.0.19: con valor, se rechaza (los temas se gestionan en Administración → Temas). */
    public String getTemaArranque() {
        return temaArranque;
    }

    public void setTemaArranque(String temaArranque) {
        this.temaArranque = temaArranque;
    }

    /** Compatibilidad con la app 1.0.19: a true, se rechaza. */
    public Boolean getSoloTema() {
        return soloTema;
    }

    public void setSoloTema(Boolean soloTema) {
        this.soloTema = soloTema;
    }
}
