package com.mikedev.mutxamelcf.service;

import java.time.LocalDate;

import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.model.TemasAppResponse;

/**
 * Temas de la pantalla de arranque de la app (TEMAS_APP): del inicio al fin, ambos incluidos, hasta 120 días. No
 * dependen de la temporada, de las categorías ni de los entrenamientos y no avisan a nadie. Crear, editar y borrar solo
 * lo hace un ADMIN_APP (la app, con {@code usuarioAppId}) o un usuario del panel (con {@code usuarioPanel}, que ya pasó
 * la seguridad web).
 */
public interface TemaAppService {

    /** Todos por fecha, con su estado, y el tema que sale hoy. */
    TemasAppResponse listar();

    TemaAppResponse obtener(Long id);

    TemaAppResponse crear(Long usuarioAppId, String usuarioPanel, TemaAppRequest request);

    TemaAppResponse actualizar(Long usuarioAppId, String usuarioPanel, Long id, TemaAppRequest request);

    void eliminar(Long usuarioAppId, String usuarioPanel, Long id);

    /** True si el usuario de la app es ADMIN_APP. */
    boolean puedeGestionar(Long usuarioAppId);

    /**
     * El tema activo en esa fecha: si se solapan, el de inicio más reciente y, a igualdad, el de mayor ID. Null si no
     * hay. No usa la caché.
     */
    TemaArranqueActivo temaActivo(LocalDate fecha);

    /**
     * El tema de hoy (Europe/Madrid), con una caché de unos minutos (nunca pasa de medianoche) que se vacía al crear,
     * editar o borrar un tema. Null si no hay.
     */
    TemaArranqueActivo temaActivoHoy();
}
