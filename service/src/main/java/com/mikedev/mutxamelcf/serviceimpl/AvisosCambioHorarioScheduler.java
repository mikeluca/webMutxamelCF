package com.mikedev.mutxamelcf.serviceimpl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada 5 minutos envía los avisos de cambio de horario que llevan 10 minutos sin nuevos cambios. */
@Component
public class AvisosCambioHorarioScheduler {

    private static final Logger logger = LoggerFactory.getLogger(AvisosCambioHorarioScheduler.class);

    private final AvisosCambioHorario avisos;

    public AvisosCambioHorarioScheduler(AvisosCambioHorario avisos) {
        this.avisos = avisos;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    public void enviarAvisosPendientes() {

        try {

            int equipos = avisos.enviarPendientes();

            if (equipos > 0) {
                logger.info("Avisos de cambio de horario tratados: {} equipos", equipos);
            }

        } catch (RuntimeException e) {
            logger.error("Ha fallado el envío de los avisos de cambio de horario", e);
        }
    }
}
