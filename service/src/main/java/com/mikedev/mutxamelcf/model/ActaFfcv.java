package com.mikedev.mutxamelcf.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * El acta oficial de un partido de la FFCV, leída de la página "Ficha de partido" que se guarda desde el navegador
 * (solo lo que se importa: no hay árbitros, técnicos, motivos, observaciones ni fotos). Es lo que viaja del servidor
 * al panel y vuelve al confirmar, así que solo tiene tipos simples.
 *
 * @param fecha  ISO (yyyy-MM-dd)
 * @param hora   HH:mm
 * @param avisos cosas raras vistas al leerla (tipo de gol desconocido, tarjetas que no cuadran...)
 */
public record ActaFfcv(
        long codacta,
        String competicion,
        String grupo,
        Integer jornada,
        String fecha,
        String hora,
        String campo,
        boolean cerrada,
        boolean suspendido,
        LadoActa local,
        LadoActa visitante,
        List<String> avisos) {

    /** Códigos de la FFCV: 100 = gol, 101 = penalti (goles); 100 = amarilla, 101 = roja directa (tarjetas). */
    public static final int GOL = 100;
    public static final int GOL_PENALTI = 101;

    public enum TipoTarjeta {
        AMARILLA, SEGUNDA_AMARILLA, ROJA
    }

    /**
     * @param goles el marcador de la cabecera
     * @param goleadores los goles del acta, uno por gol
     * @param tarjetas solo las de jugadores (las de técnicos no se leen)
     */
    public record LadoActa(
            String equipo,
            int goles,
            List<JugadorActa> jugadores,
            List<GolActa> goleadores,
            List<CambioActa> cambios,
            List<TarjetaActa> tarjetas) {
    }

    /** @param codigo codjugador de la FFCV */
    public record JugadorActa(
            long codigo,
            Integer dorsal,
            String nombre,
            boolean titular,
            boolean suplente,
            boolean capitan,
            boolean portero,
            String posicion) {
    }

    /** @param tipoDesconocido true si el código de gol no es 100 ni 101 (propia puerta u otro): hay que revisarlo */
    public record GolActa(long codigo, String nombre, int minuto, int tipo, boolean penalti, boolean tipoDesconocido) {
    }

    public record CambioActa(int minuto, long codigoEntra, Integer dorsalEntra, String nombreEntra, long codigoSale,
            Integer dorsalSale, String nombreSale) {
    }

    /** @param adicional minutos añadidos (45+3 → minuto 45, adicional 3); null si no hay */
    public record TarjetaActa(long codigo, String nombre, Integer dorsal, int minuto, Integer adicional,
            TipoTarjeta tipo) {
    }

    public LocalDate fechaLocal() {
        return LocalDate.parse(fecha);
    }

    /** Fecha y hora de inicio del partido (medianoche si la hora no es válida). */
    public LocalDateTime inicio() {

        LocalTime hora;

        try {
            hora = LocalTime.parse(this.hora);
        } catch (RuntimeException e) {
            hora = LocalTime.MIDNIGHT;
        }

        return LocalDateTime.of(fechaLocal(), hora);
    }
}
