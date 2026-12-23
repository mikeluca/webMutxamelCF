package com.mikedev.mutxamelcf.model;

/**
 * Cuerpo de POST /api/app/partidos/{id}/suspender.
 *
 * @param motivo opcional (maximo 200 caracteres): lo ve cualquiera en la app y en la web
 * @param avisar true para avisar al equipo; sin indicarlo, false
 */
public record SuspenderPartidoRequest(String motivo, boolean avisar) {
}
