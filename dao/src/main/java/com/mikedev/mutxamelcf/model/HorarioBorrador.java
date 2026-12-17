package com.mikedev.mutxamelcf.model;

import java.sql.Timestamp;

/**
 * Una fila del borrador de horarios del panel (HORARIOS_BORRADOR, SQL 2026-12-20). {@code horarioId} es el horario
 * publicado que copia (nulo si es nuevo) y {@code baseFechaActualizacion} la FECHA_ACTUALIZACION que tenía al copiarlo.
 */
public class HorarioBorrador {

    private Long id;
    private Long temporadaId;
    private Long horarioId;
    private Long equipoId;
    private Integer diaSemana;
    private String hora;
    private String horaFin;
    private String lugar;
    private String observaciones;
    private String zona;
    private boolean activo = true;
    private boolean borrado;
    private boolean editado;
    private Timestamp baseFechaActualizacion;
    private String usuarioPanel;
    private Timestamp fechaActualizacion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTemporadaId() { return temporadaId; }
    public void setTemporadaId(Long temporadaId) { this.temporadaId = temporadaId; }

    public Long getHorarioId() { return horarioId; }
    public void setHorarioId(Long horarioId) { this.horarioId = horarioId; }

    public Long getEquipoId() { return equipoId; }
    public void setEquipoId(Long equipoId) { this.equipoId = equipoId; }

    public Integer getDiaSemana() { return diaSemana; }
    public void setDiaSemana(Integer diaSemana) { this.diaSemana = diaSemana; }

    public String getHora() { return hora; }
    public void setHora(String hora) { this.hora = hora; }

    public String getHoraFin() { return horaFin; }
    public void setHoraFin(String horaFin) { this.horaFin = horaFin; }

    public String getLugar() { return lugar; }
    public void setLugar(String lugar) { this.lugar = lugar; }

    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    /** True si el horario publicado se quitará al cargar el borrador. */
    public boolean isBorrado() { return borrado; }
    public void setBorrado(boolean borrado) { this.borrado = borrado; }

    /**
     * True si la fila se ha tocado en el panel (guardar, borrar, recuperar; las nuevas siempre). Una fila copiada y sin tocar
     * sigue a lo publicado: nunca cuenta como cambio del borrador.
     */
    public boolean isEditado() { return editado; }
    public void setEditado(boolean editado) { this.editado = editado; }

    public Timestamp getBaseFechaActualizacion() { return baseFechaActualizacion; }
    public void setBaseFechaActualizacion(Timestamp baseFechaActualizacion) { this.baseFechaActualizacion = baseFechaActualizacion; }

    public String getUsuarioPanel() { return usuarioPanel; }
    public void setUsuarioPanel(String usuarioPanel) { this.usuarioPanel = usuarioPanel; }

    public Timestamp getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(Timestamp fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
    public String getZona() { return zona; }
    public void setZona(String zona) { this.zona = zona; }

}
