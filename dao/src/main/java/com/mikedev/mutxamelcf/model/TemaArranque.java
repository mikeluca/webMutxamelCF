package com.mikedev.mutxamelcf.model;

/**
 * Tema de la pantalla de arranque de la app (1.0.19 o posterior) en una época festiva. Un periodo festivo de todo el club
 * puede llevar uno; mientras dura, {@code GET /api/public/app/version} lo devuelve como {@code temaArranque}.
 * El orden es el del desplegable del panel.
 */
public enum TemaArranque {

    NAVIDAD("Navidad"),
    ANO_NUEVO("Año Nuevo"),
    REYES("Día de Reyes"),
    PASCUA("Pascua"),
    HOGUERAS("Hogueras (Fogueres)"),
    VERANO("Verano"),
    DIA_COMUNITAT("Día de la Comunitat Valenciana (9 d'Octubre)"),
    MOROS_CRISTIANS("Festes de Moros i Cristians"),
    CANCER_MAMA("Día del cáncer de mama");

    private final String etiqueta;

    TemaArranque(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** El nombre que se ve en el panel. */
    public String etiqueta() {
        return etiqueta;
    }

    /** Vacío o nulo: sin tema (null). Un valor que no es de la lista: {@link IllegalArgumentException}. */
    public static TemaArranque desde(String valor) {

        if (valor == null || valor.isBlank()) {
            return null;
        }

        String limpio = valor.trim();

        for (TemaArranque tema : values()) {
            if (tema.name().equals(limpio)) {
                return tema;
            }
        }

        throw new IllegalArgumentException("El tema de arranque '" + limpio + "' no existe");
    }
}
