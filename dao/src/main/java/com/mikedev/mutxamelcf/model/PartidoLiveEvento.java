package com.mikedev.mutxamelcf.model;

import java.time.LocalDateTime;

/**
 * Un hecho del partido en directo (inicio, gol, descanso...). El marcador y la
 * fase se calculan con los eventos no anulados; deshacer solo marca ANULADO.
 */
public class PartidoLiveEvento {

    public static final String INICIO = "INICIO";
    public static final String GOL_FAVOR = "GOL_FAVOR";
    public static final String GOL_CONTRA = "GOL_CONTRA";
    public static final String DESCANSO = "DESCANSO";
    public static final String SEGUNDA_PARTE = "SEGUNDA_PARTE";
    public static final String FINAL = "FINAL";
    public static final String CAMBIO = "CAMBIO";
    public static final String TARJETA_AMARILLA = "TARJETA_AMARILLA";
    public static final String TARJETA_ROJA = "TARJETA_ROJA";

    /** Origen de un evento: la retransmisión en directo (por defecto) o el acta oficial de la FFCV. */
    public static final String ORIGEN_DIRECTO = "DIRECTO";
    public static final String ORIGEN_ACTA_FFCV = "ACTA_FFCV";

    private Long id;
    private Long partidoId;
    private String tipo;
    private Long jugadorId;
    private String autorTexto;

    /** Solo en un CAMBIO: el jugador que entra (jugadorId es el que sale). */
    private Long jugadorEntraId;

    /** true en una tarjeta a un jugador del rival (jugadorId es null); false en todo lo demás. */
    private boolean rival;

    /** Dorsal del rival (0-99) en un GOL_CONTRA o en una tarjeta del rival; null si no se indicó. */
    private Integer dorsalRival;

    /** true en un gol de penalti (GOL_FAVOR o GOL_CONTRA); por ahora solo lo marca la importación del acta de la FFCV. */
    private boolean penalti;

    /** Minuto del partido en que ocurrió (goles, cambios y tarjetas); null si no consta. */
    private Integer minuto;
    /** Null en los eventos del acta de la FFCV (nadie de la app los registra). */
    private Long usuarioAppId;

    private String origen = ORIGEN_DIRECTO;
    private LocalDateTime fecha;
    private boolean anulado;
    private LocalDateTime fechaAnulacion;

    // Solo en un FINAL: lo que había en PARTIDOS antes de guardar el resultado.
    private String resultadoAnterior;
    private Integer golesFavorAnterior;
    private Integer golesContraAnterior;
    private Boolean avisoAnterior;
    private boolean estadisticasGuardadas;

    public PartidoLiveEvento() {
        super();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPartidoId() {
        return partidoId;
    }

    public void setPartidoId(Long partidoId) {
        this.partidoId = partidoId;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public Long getJugadorId() {
        return jugadorId;
    }

    public void setJugadorId(Long jugadorId) {
        this.jugadorId = jugadorId;
    }

    public Long getJugadorEntraId() {
        return jugadorEntraId;
    }

    public void setJugadorEntraId(Long jugadorEntraId) {
        this.jugadorEntraId = jugadorEntraId;
    }

    public boolean isRival() {
        return rival;
    }

    public void setRival(boolean rival) {
        this.rival = rival;
    }

    public Integer getDorsalRival() {
        return dorsalRival;
    }

    public void setDorsalRival(Integer dorsalRival) {
        this.dorsalRival = dorsalRival;
    }

    public boolean isPenalti() {
        return penalti;
    }

    public void setPenalti(boolean penalti) {
        this.penalti = penalti;
    }

    public String getAutorTexto() {
        return autorTexto;
    }

    public void setAutorTexto(String autorTexto) {
        this.autorTexto = autorTexto;
    }

    public Integer getMinuto() {
        return minuto;
    }

    public void setMinuto(Integer minuto) {
        this.minuto = minuto;
    }

    public String getOrigen() {
        return origen;
    }

    public void setOrigen(String origen) {
        this.origen = origen;
    }

    public Long getUsuarioAppId() {
        return usuarioAppId;
    }

    public void setUsuarioAppId(Long usuarioAppId) {
        this.usuarioAppId = usuarioAppId;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public void setFecha(LocalDateTime fecha) {
        this.fecha = fecha;
    }

    public boolean isAnulado() {
        return anulado;
    }

    public void setAnulado(boolean anulado) {
        this.anulado = anulado;
    }

    public LocalDateTime getFechaAnulacion() {
        return fechaAnulacion;
    }

    public void setFechaAnulacion(LocalDateTime fechaAnulacion) {
        this.fechaAnulacion = fechaAnulacion;
    }

    public String getResultadoAnterior() {
        return resultadoAnterior;
    }

    public void setResultadoAnterior(String resultadoAnterior) {
        this.resultadoAnterior = resultadoAnterior;
    }

    public Integer getGolesFavorAnterior() {
        return golesFavorAnterior;
    }

    public void setGolesFavorAnterior(Integer golesFavorAnterior) {
        this.golesFavorAnterior = golesFavorAnterior;
    }

    public Integer getGolesContraAnterior() {
        return golesContraAnterior;
    }

    public void setGolesContraAnterior(Integer golesContraAnterior) {
        this.golesContraAnterior = golesContraAnterior;
    }

    public Boolean getAvisoAnterior() {
        return avisoAnterior;
    }

    public void setAvisoAnterior(Boolean avisoAnterior) {
        this.avisoAnterior = avisoAnterior;
    }

    public boolean isEstadisticasGuardadas() {
        return estadisticasGuardadas;
    }

    public void setEstadisticasGuardadas(boolean estadisticasGuardadas) {
        this.estadisticasGuardadas = estadisticasGuardadas;
    }

}
