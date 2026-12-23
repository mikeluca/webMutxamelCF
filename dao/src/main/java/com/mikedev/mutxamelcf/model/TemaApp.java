package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;

/**
 * Un tema de la pantalla de arranque de la app: del {@code fechaInicio} al {@code fechaFin}, ambos incluidos. No depende
 * de la temporada, de las categorias ni de los entrenamientos y no avisa a nadie (TEMAS_APP).
 */
public class TemaApp {

    private Long id;
    private String nombre;
    private TemaArranque tema;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Long creadoPorUsuarioAppId;
    private String creadoPorPanel;

    public boolean contiene(LocalDate fecha) {
        return fecha != null && !fecha.isBefore(fechaInicio) && !fecha.isAfter(fechaFin);
    }

    /** Los dias que dura, con los dos extremos. */
    public long dias() {
        return fechaFin.toEpochDay() - fechaInicio.toEpochDay() + 1;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public TemaArranque getTema() {
        return tema;
    }

    public void setTema(TemaArranque tema) {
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
