package com.mikedev.mutxamelcf.dao;

import java.time.LocalDate;
import java.util.List;

import com.mikedev.mutxamelcf.model.TemaApp;

/** Temas de la pantalla de arranque de la app (TEMAS_APP). */
public interface TemaAppDao {

    /** Guarda el tema y lo devuelve con su ID. */
    TemaApp crear(TemaApp tema);

    void actualizar(TemaApp tema);

    void eliminar(Long id);

    /** Null si no existe. */
    TemaApp obtenerPorId(Long id);

    /** Todos, por fecha de inicio, fecha de fin e ID. */
    List<TemaApp> obtenerTodos();

    /**
     * Los que contienen esa fecha (inicio y fin incluidos), el que gana primero: inicio mas reciente y, a igualdad, el
     * de mayor ID.
     */
    List<TemaApp> obtenerActivos(LocalDate fecha);
}
