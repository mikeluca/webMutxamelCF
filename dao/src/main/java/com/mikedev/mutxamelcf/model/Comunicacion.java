package com.mikedev.mutxamelcf.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Comunicacion {

    /** Cómo se llama en la app el autor de un aviso del club (sin autor: USUARIO_AUTOR_ID NULL). Igual en los tres idiomas. */
    public static final String NOMBRE_CLUB = "Mutxamel CF";

    /** El "rol" del autor de un aviso del club. */
    public static final String ROL_CLUB = "CLUB";

    /** El id con el que la API (y el hilo de chat) representa al club: no es ninguna cuenta. */
    public static final long ID_CLUB = 0L;

    private Long id;
    private String titulo;
    private String contenido;
    private Long usuarioAutorId;
    private LocalDateTime fechaCreacion;
    private LocalDateTime fechaPublicacion;
    private Integer activa;
    private String tipo;

    /**
     * Id de la otra persona de la conversación privada, desde el punto
     * de vista del usuario consultado. Solo se rellena en las
     * consultas de conversaciones/resumen de chats privados; en el
     * resto de consultas queda null.
     */
    private Long contraparteId;

    /** Las imágenes (hasta 3) de un aviso a equipos o categorías; vacía si no tiene. Solo se rellena al servir la comunicación. */
    private List<ComunicacionImagenInfo> imagenes = new ArrayList<>();

    public Comunicacion() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getContenido() {
        return contenido;
    }

    public void setContenido(String contenido) {
        this.contenido = contenido;
    }

    public Long getUsuarioAutorId() {
        return usuarioAutorId;
    }

    public void setUsuarioAutorId(Long usuarioAutorId) {
        this.usuarioAutorId = usuarioAutorId;
    }

    public LocalDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(LocalDateTime fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }

    public LocalDateTime getFechaPublicacion() {
        return fechaPublicacion;
    }

    public void setFechaPublicacion(LocalDateTime fechaPublicacion) {
        this.fechaPublicacion = fechaPublicacion;
    }

    public Integer getActiva() {
        return activa;
    }

    public void setActiva(Integer activa) {
        this.activa = activa;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    /** Un aviso firmado por el club, sin autor (USUARIO_AUTOR_ID NULL). */
    public boolean isDelClub() {
        return usuarioAutorId == null;
    }

    /** El id del autor tal como lo da la API: 0 si lo firma el club. */
    public long autorIdParaApi() {
        return usuarioAutorId == null ? ID_CLUB : usuarioAutorId;
    }

    public Long getContraparteId() {
        return contraparteId;
    }

    public void setContraparteId(Long contraparteId) {
        this.contraparteId = contraparteId;
    }

    public List<ComunicacionImagenInfo> getImagenes() {
        return imagenes;
    }

    public void setImagenes(List<ComunicacionImagenInfo> imagenes) {
        this.imagenes = imagenes == null ? new ArrayList<>() : imagenes;
    }
}
