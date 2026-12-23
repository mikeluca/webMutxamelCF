package com.mikedev.mutxamelcf.model;

import java.time.LocalDateTime;
import java.util.Date;

import org.springframework.format.annotation.DateTimeFormat;

public class PartidoDTO {

	private Long id;
	private Long equipoId;
	private String equipo;
	private String categoria;
	private String deporte;
	private String rival;
	private String resultado;
	private String tipo;
	@DateTimeFormat(pattern = "dd/MM/yyyy")
	private Date dia;
	private String diaFormateado;
	private String hora;
	private String campo;
	/** true si el Mutxamel juega como local (se muestra a la izquierda). */
	private boolean local = true;
	private boolean cancelado;
	/** true si el partido esta suspendido (se jugara otro dia). Las apps 1.0.18 y 1.0.19 lo ignoran. */
	private boolean suspendido;
	/** Motivo de la suspension; null si no hay o no esta suspendido. */
	private String motivoSuspension;
	/**
	 * Solo se rellena cuando se pide el calendario de un jugador
	 * concreto: {@code true}/{@code false} si el partido ya tiene
	 * convocatoria y el jugador está o no en ella, {@code null} si el
	 * partido todavía no tiene convocatoria creada (no aplica, no "no
	 * convocado").
	 */
	private Boolean convocado;
	/**
	 * Solo en el calendario de un jugador concreto: el partido es de otro equipo y el jugador juega en él como
	 * invitado autorizado (docs/convocatoria-invitados.md).
	 */
	private boolean invitado;
	/*
	 * Solo en el calendario de un jugador concreto (JUGADOR/FAMILIAR): si ha
	 * justificado su ausencia y por qué, si todavía puede justificarla (o
	 * retirarla) y hasta cuándo.
	 */
	private boolean ausenciaJustificada;
	private String motivoAusencia;
	private boolean puedeJustificar;
	private LocalDateTime limiteJustificacion;

	public PartidoDTO() {
		super();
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

	public String getEquipo() {
		return equipo;
	}

	public void setEquipo(String equipo) {
		this.equipo = equipo;
	}

	public String getCategoria() {
		return categoria;
	}

	public void setCategoria(String categoria) {
		this.categoria = categoria;
	}

	public String getDeporte() {
		return deporte;
	}

	public void setDeporte(String deporte) {
		this.deporte = deporte;
	}

	/** El rival se ha retirado de la competición: el partido no se juega (la app pone "Rival retirado"). */
	public boolean isRivalRetirado() {
		return com.mikedev.mutxamelcf.model.RivalRetirado.es(rival);
	}

	public String getRival() {
		return rival;
	}

	public void setRival(String rival) {
		this.rival = rival;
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

	public Date getDia() {
		return dia;
	}

	public void setDia(Date dia) {
		this.dia = dia;
	}

	public String getDiaFormateado() {
		return diaFormateado;
	}

	public void setDiaFormateado(String diaFormateado) {
		this.diaFormateado = diaFormateado;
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

	public boolean isAusenciaJustificada() {
		return ausenciaJustificada;
	}

	public void setAusenciaJustificada(boolean ausenciaJustificada) {
		this.ausenciaJustificada = ausenciaJustificada;
	}

	public String getMotivoAusencia() {
		return motivoAusencia;
	}

	public void setMotivoAusencia(String motivoAusencia) {
		this.motivoAusencia = motivoAusencia;
	}

	public boolean isPuedeJustificar() {
		return puedeJustificar;
	}

	public void setPuedeJustificar(boolean puedeJustificar) {
		this.puedeJustificar = puedeJustificar;
	}

	public LocalDateTime getLimiteJustificacion() {
		return limiteJustificacion;
	}

	public void setLimiteJustificacion(LocalDateTime limiteJustificacion) {
		this.limiteJustificacion = limiteJustificacion;
	}

	/**
	 * Solo en partidos-sin-convocatoria: si el partido ya tiene una convocatoria (puede
	 * ocurrir con el partido pedido con incluirPartidoId). null en el resto de listados.
	 */
	private Boolean tieneConvocatoria;

	public Boolean getTieneConvocatoria() {
		return tieneConvocatoria;
	}

	public void setTieneConvocatoria(Boolean tieneConvocatoria) {
		this.tieneConvocatoria = tieneConvocatoria;
	}

	public Boolean getConvocado() {
		return convocado;
	}

	public void setConvocado(Boolean convocado) {
		this.convocado = convocado;
	}

	public boolean isInvitado() {
		return invitado;
	}

	public void setInvitado(boolean invitado) {
		this.invitado = invitado;
	}


	/** true si es local y se juega en Els Oms (CampoCartel.esElsOms). */
	private boolean enCasaElsOms = true;

	public boolean isEnCasaElsOms() {
		return enCasaElsOms;
	}

	public void setEnCasaElsOms(boolean enCasaElsOms) {
		this.enCasaElsOms = enCasaElsOms;
	}

	public boolean isLocal() {
		return local;
	}

	public void setLocal(boolean local) {
		this.local = local;
	}


	/**
	 * Ruta relativa a la URL base del escudo del club rival (/api/public/escudos-rivales/{id}?v=N); null si no tiene.
	 */
	private String escudoRivalUrl;

	/** true si el rival es un equipo de nuestro club (la app pone nuestro escudo). */
	private boolean rivalEsPropio;

	public String getEscudoRivalUrl() {
		return escudoRivalUrl;
	}

	public void setEscudoRivalUrl(String escudoRivalUrl) {
		this.escudoRivalUrl = escudoRivalUrl;
	}

	public boolean isRivalEsPropio() {
		return rivalEsPropio;
	}

	public void setRivalEsPropio(boolean rivalEsPropio) {
		this.rivalEsPropio = rivalEsPropio;
	}

}
