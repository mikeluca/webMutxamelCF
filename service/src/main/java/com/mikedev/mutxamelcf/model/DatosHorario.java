package com.mikedev.mutxamelcf.model;

/** Los datos de un horario que se comparan entre el borrador y lo publicado. */
public record DatosHorario(Integer diaSemana, String hora, String horaFin, String lugar, boolean activo,
        String observaciones, String zona) {

    /** Sin observaciones ni zona. */
    public DatosHorario(Integer diaSemana, String hora, String horaFin, String lugar, boolean activo) {
        this(diaSemana, hora, horaFin, lugar, activo, null, null);
    }

    /** Sin zona. */
    public DatosHorario(Integer diaSemana, String hora, String horaFin, String lugar, boolean activo,
            String observaciones) {
        this(diaSemana, hora, horaFin, lugar, activo, observaciones, null);
    }

    private static final String[] DIAS = { "", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo" };

    /** "Martes 18:00–19:30 · Els Oms" (más "· inactivo" si lo está). */
    public String resumen() {

        StringBuilder texto = new StringBuilder();

        texto.append(diaSemana != null && diaSemana >= 1 && diaSemana <= 7 ? DIAS[diaSemana] : "?");
        texto.append(' ').append(hora == null ? "" : hora);

        if (horaFin != null && !horaFin.isBlank()) {
            texto.append('–').append(horaFin);
        }

        if (lugar != null && !lugar.isBlank()) {
            texto.append(" · ").append(lugar);
        }

        if (zona != null && !zona.isBlank()) {
            try {
                texto.append(" · ").append(com.mikedev.mutxamelcf.serviceimpl.ZonaCampo.valueOf(zona).getNombre());
            } catch (IllegalArgumentException e) {
                texto.append(" · ").append(zona);
            }
        }

        if (!activo) {
            texto.append(" · inactivo");
        }

        if (observaciones != null && !observaciones.isBlank()) {
            texto.append(" · 📝 ").append(observaciones);
        }

        return texto.toString();
    }
}
