package com.mikedev.mutxamelcf.mvc.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.mikedev.mutxamelcf.service.UsuarioAppService;

import jakarta.annotation.PreDestroy;

/**
 * Anota "la última vez que el usuario usó la app" (USUARIOS_APP.FECHA_ULTIMO_ACCESO) a partir de sus peticiones
 * autenticadas, no solo del login: la sesión se conserva en el móvil y casi nadie vuelve a iniciar sesión.
 *
 * Para no cargar la base de datos escribe, como mucho, una vez por usuario cada
 * {@code app.ultimo-acceso.intervalo-minutos} (en memoria: tras reiniciar se vuelve a escribir en la primera petición).
 * La escritura va en un hilo aparte, fuera de la transacción de la petición, y un fallo solo se registra como aviso:
 * nunca rompe ni retrasa la petición.
 */
@Component
public class UltimoAccesoRegistrador {

    private static final Logger logger = LoggerFactory.getLogger(UltimoAccesoRegistrador.class);

    /** Las entradas más viejas que esto ya no frenan nada (el intervalo es de minutos): se purgan. */
    private static final Duration RETENCION = Duration.ofDays(1);

    private static final Duration PERIODO_PURGA = Duration.ofHours(1);

    private final UsuarioAppService usuarioAppService;
    private final Duration intervalo;
    private final Clock reloj;
    private final Executor ejecutor;
    private final ThreadPoolExecutor ejecutorPropio;

    private final ConcurrentHashMap<Long, Instant> ultimaEscritura = new ConcurrentHashMap<>();
    private volatile Instant ultimaPurga;

    @Autowired
    public UltimoAccesoRegistrador(UsuarioAppService usuarioAppService,
            @Value("${app.ultimo-acceso.intervalo-minutos:10}") long intervaloMinutos) {

        this.usuarioAppService = usuarioAppService;
        this.intervalo = Duration.ofMinutes(Math.max(0, intervaloMinutos));
        this.reloj = Clock.systemUTC();

        // Un solo hilo y cola acotada: si la base de datos va lenta se descartan anotaciones, no se acumulan.
        this.ejecutorPropio = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(200),
                tarea -> {
                    Thread hilo = new Thread(tarea, "ultimo-acceso");
                    hilo.setDaemon(true);
                    return hilo;
                }, new ThreadPoolExecutor.DiscardPolicy());
        this.ejecutor = ejecutorPropio;
        this.ultimaPurga = reloj.instant();
    }

    /** Para los tests: reloj y ejecutor propios (p. ej. {@code Runnable::run}). */
    UltimoAccesoRegistrador(UsuarioAppService usuarioAppService, Duration intervalo, Clock reloj, Executor ejecutor) {

        this.usuarioAppService = usuarioAppService;
        this.intervalo = intervalo;
        this.reloj = reloj;
        this.ejecutor = ejecutor;
        this.ejecutorPropio = null;
        this.ultimaPurga = reloj.instant();
    }

    @PreDestroy
    void cerrar() {
        if (ejecutorPropio != null) {
            ejecutorPropio.shutdown();
        }
    }

    /** Llamar con un usuario ya autenticado. No lanza nunca. */
    public void registrarUso(int usuarioId) {

        try {

            Instant ahora = reloj.instant();
            boolean[] escribir = { false };

            ultimaEscritura.compute((long) usuarioId, (id, anterior) -> {
                if (anterior == null || !ahora.isBefore(anterior.plus(intervalo))) {
                    escribir[0] = true;
                    return ahora;
                }
                return anterior;
            });

            purgarSiToca(ahora);

            if (!escribir[0]) {
                return;
            }

            ejecutor.execute(() -> escribir(usuarioId));

        } catch (RuntimeException e) {
            logger.warn("No se ha podido anotar el último acceso del usuario {}", usuarioId, e);
        }
    }

    private void escribir(int usuarioId) {
        try {
            usuarioAppService.actualizarUltimoAcceso(usuarioId);
        } catch (RuntimeException e) {
            // Se vuelve a intentar en la siguiente petición, sin esperar al intervalo.
            ultimaEscritura.remove((long) usuarioId);
            logger.warn("No se ha podido actualizar el último acceso del usuario {}: {}", usuarioId, e.toString());
        }
    }

    private void purgarSiToca(Instant ahora) {
        if (Duration.between(ultimaPurga, ahora).compareTo(PERIODO_PURGA) < 0) {
            return;
        }
        ultimaPurga = ahora;
        Instant limite = ahora.minus(RETENCION);
        ultimaEscritura.values().removeIf(instante -> instante.isBefore(limite));
    }

    int entradasEnMemoria() {
        return ultimaEscritura.size();
    }
}
