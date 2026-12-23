package com.mikedev.mutxamelcf.model;

import java.sql.Timestamp;
import java.util.Date;

public class Partido {

    public static final String ORIGEN_MANUAL = "MANUAL";
    public static final String ORIGEN_FFCV = "FFCV";

    private Long id;
    private Long equipoId;
    private String rival;
    private Date dia;
    private String hora;
    private String campo;
    private String resultado;
    private String tipo;
    private Long usuarioActualizoId;
    private Timestamp fechaActualizacion;
    private boolean cancelado;
    private Integer golesFavor;
    private Integer golesContra;

    /*
     * Bookkeeping interno del recordatorio automático de resultado
     * pendiente (RecordatorioResultadoPartidoScheduler): NO se expone en
     * PartidoDTO ni en ninguna respuesta de la API.
     */
    private boolean avisoResultadoEnviado;

    /*
     * MANUAL (alta desde el panel/app) o FFCV (importado del CSV de la
     * intranet de la FFCV). El importador solo toca los partidos FFCV.
     */
    private String origen = ORIGEN_MANUAL;
    private Integer jornada;

    /** true si el Mutxamel juega como local (columna ES_LOCAL). */
    private boolean local = true;

    private Long clubRivalId;
    private Long escudoRivalVersion;

    /*
     * Suspendido: se jugara otro dia (no es lo mismo que cancelado). Mientras lo este no se pide resultado ni
     * convocatoria. El motivo (max. 200) es opcional y lo ve cualquiera. Se escriben solo con PartidoDao.suspender /
     * quitarSuspension.
     */
    private boolean suspendido;
    private String motivoSuspension;

    public Partido() {
        super();
    }

    public Partido(
            Long id,
            Long equipoId,
            String rival,
            Date dia,
            String hora,
            String campo,
            String resultado,
            String tipo,
            Long usuarioActualizoId,
            Timestamp fechaActualizacion) {

        super();
        this.id = id;
        this.equipoId = equipoId;
        this.rival = rival;
        this.dia = dia;
        this.hora = hora;
        this.campo = campo;
        this.resultado = resultado;
        this.tipo = tipo;
        this.usuarioActualizoId = usuarioActualizoId;
        this.fechaActualizacion = fechaActualizacion;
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

    /** El rival se ha retirado de la competición: el partido no se juega (ver {@link RivalRetirado}). */
    public boolean isRivalRetirado() {
        return RivalRetirado.es(rival);
    }

    public String getRival() {
        return rival;
    }

    public void setRival(String rival) {
        this.rival = rival;
    }

    public Date getDia() {
        return dia;
    }

    public void setDia(Date dia) {
        this.dia = dia;
    }

    public String getHora() {
        return hora;
    }

    public void setHora(String hora) {
        this.hora = hora;
    }

    public String getCampo() {
        return campo;
    }

    public void setCampo(String campo) {
        this.campo = campo;
    }

    public String getResultado() {
        return resultado;
    }

    public void setResultado(String resultado) {
        this.resultado = resultado;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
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

    /** La regla unica del partido suspendido (SUSPENDIDO = 1 en SQL). */
    public boolean isSuspendido() {
        return suspendido;
    }

    public void setSuspendido(boolean suspendido) {
        this.suspendido = suspendido;
    }

    public String getMotivoSuspension() {
        return motivoSuspension;
    }

    public void setMotivoSuspension(String motivoSuspension) {
        this.motivoSuspension = motivoSuspension;
    }

    public boolean isCancelado() {
        return cancelado;
    }

    public void setCancelado(boolean cancelado) {
        this.cancelado = cancelado;
    }

    public Integer getGolesFavor() {
        return golesFavor;
    }

    public void setGolesFavor(Integer golesFavor) {
        this.golesFavor = golesFavor;
    }

    public Integer getGolesContra() {
        return golesContra;
    }

    public void setGolesContra(Integer golesContra) {
        this.golesContra = golesContra;
    }

    public boolean isAvisoResultadoEnviado() {
        return avisoResultadoEnviado;
    }

    public void setAvisoResultadoEnviado(boolean avisoResultadoEnviado) {
        this.avisoResultadoEnviado = avisoResultadoEnviado;
    }

    public String getOrigen() {
        return origen;
    }

    public void setOrigen(String origen) {
        this.origen = origen;
    }

    /**
     * Club rival del partido (CLUB_RIVAL_ID); null si todavía no está enlazado. Solo lectura de las consultas:
     * se escribe con PartidoDao.actualizarClubRival.
     */
    public Long getClubRivalId() {
        return clubRivalId;
    }

    public void setClubRivalId(Long clubRivalId) {
        this.clubRivalId = clubRivalId;
    }

    /** ESCUDO_VERSION del club rival si tiene escudo; null si no hay club o no tiene escudo. */
    public Long getEscudoRivalVersion() {
        return escudoRivalVersion;
    }

    public void setEscudoRivalVersion(Long escudoRivalVersion) {
        this.escudoRivalVersion = escudoRivalVersion;
    }

    public boolean isLocal() {
        return local;
    }

    public void setLocal(boolean local) {
        this.local = local;
    }

    public Integer getJornada() {
        return jornada;
    }

    public void setJornada(Integer jornada) {
        this.jornada = jornada;
    }

}
