package com.mikedev.mutxamelcf.mvc.config;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

/** Texto de la columna "Última vez en la app" del panel: "Nunca", "Hoy, 18:42", "Ayer, 09:10" o "dd/MM/yyyy HH:mm". */
@Component("fechaAccesoFormateador")
public class FechaAccesoFormateador {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter COMPLETA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Clock reloj;

    public FechaAccesoFormateador() {
        this(Clock.systemDefaultZone());
    }

    FechaAccesoFormateador(Clock reloj) {
        this.reloj = reloj;
    }

    public String formatear(Timestamp fecha) {

        if (fecha == null) {
            return "Nunca";
        }

        LocalDateTime momento = fecha.toLocalDateTime();
        LocalDate hoy = LocalDate.now(reloj);

        if (momento.toLocalDate().equals(hoy)) {
            return "Hoy, " + HORA.format(momento);
        }
        if (momento.toLocalDate().equals(hoy.minusDays(1))) {
            return "Ayer, " + HORA.format(momento);
        }
        return COMPLETA.format(momento);
    }
}
