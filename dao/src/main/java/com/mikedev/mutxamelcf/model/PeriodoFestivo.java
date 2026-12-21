package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Un periodo festivo (Navidad, Semana Santa…): del {@code fechaInicio} al {@code fechaFin}, ambos incluidos, el horario
 * semanal no genera entrenamientos. Con {@code todoElClub} afecta a todos los equipos; si no, solo a los de sus
 * {@code categorias} (EQUIPO.CATEGORIA).
 */
public class PeriodoFestivo {

    private Long id;
    private Long temporadaId;
    private String nombre;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private boolean todoElClub = true;
    private List<String> categorias = new ArrayList<>();
    private Long creadoPorUsuarioAppId;
    private String creadoPorPanel;
    /** Tema de la pantalla de arranque de la app mientras dura el periodo; solo con {@code todoElClub}. Null: sin tema. */
    private TemaArranque temaArranque;
    /** El periodo solo sirve para el tema: no quita entrenamientos, no avisa ni sale como festivo en el calendario. */
    private boolean soloTema;

    public TemaArranque getTemaArranque() {
        return temaArranque;
    }

    public void setTemaArranque(TemaArranque temaArranque) {
        this.temaArranque = temaArranque;
    }

    public boolean isSoloTema() {
        return soloTema;
    }

    public void setSoloTema(boolean soloTema) {
        this.soloTema = soloTema;
    }

    public boolean contiene(LocalDate fecha) {
        return fecha != null && !fecha.isBefore(fechaInicio) && !fecha.isAfter(fechaFin);
    }

    /** Los días que dura, con los dos extremos. */
    public long dias() {
        return fechaFin.toEpochDay() - fechaInicio.toEpochDay() + 1;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTemporadaId() {
        return temporadaId;
    }

    public void setTemporadaId(Long temporadaId) {
        this.temporadaId = temporadaId;
    }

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

    public boolean isTodoElClub() {
        return todoElClub;
    }

    public void setTodoElClub(boolean todoElClub) {
        this.todoElClub = todoElClub;
    }

    public List<String> getCategorias() {
        return categorias;
    }

    public void setCategorias(List<String> categorias) {
        this.categorias = categorias == null ? new ArrayList<>() : new ArrayList<>(categorias);
    }

    public Long getCreadoPorUsuarioAppId() {
        return creadoPorUsuarioAppId;
    }

    public void setCreadoPorUsuarioAppId(Long creadoPorUsuarioAppId) {
        this.creadoPorUsuarioAppId = creadoPorUsuarioAppId;
    }

    public String getCreadoPorPanel() {
        return creadoPorPanel;
    }

    public void setCreadoPorPanel(String creadoPorPanel) {
        this.creadoPorPanel = creadoPorPanel;
    }
}
