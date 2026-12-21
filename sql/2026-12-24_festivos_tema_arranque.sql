-- Tema de arranque de la app por época festiva.
-- Un periodo festivo de Todo el club puede llevar un tema: mientras dura, la pantalla de arranque de la app
-- (versión 1.0.19 o posterior) muestra los adornos de esa época. NULL = sin tema (lo de siempre).
-- SOLO_TEMA = 1: el periodo solo sirve para el tema (Día del cáncer de mama, Moros i Cristians...) y NO quita
-- entrenamientos, no avisa a nadie ni sale como festivo en el calendario. Por defecto 0 (un festivo de siempre).
-- Ejecutar como SYSTEM. Los permisos y el sinónimo de USER_WEB.PERIODOS_FESTIVOS ya existen.

ALTER TABLE PERIODOS_FESTIVOS ADD (
    TEMA_ARRANQUE VARCHAR2(20 CHAR) NULL,
    SOLO_TEMA     NUMBER(1) DEFAULT 0 NOT NULL
);

ALTER TABLE PERIODOS_FESTIVOS ADD CONSTRAINT CK_FESTIVO_TEMA
    CHECK (TEMA_ARRANQUE IS NULL OR TEMA_ARRANQUE IN (
        'NAVIDAD', 'ANO_NUEVO', 'REYES', 'PASCUA', 'HOGUERAS', 'VERANO',
        'DIA_COMUNITAT', 'MOROS_CRISTIANS', 'CANCER_MAMA'));

ALTER TABLE PERIODOS_FESTIVOS ADD CONSTRAINT CK_FESTIVO_SOLO_TEMA
    CHECK (SOLO_TEMA IN (0, 1) AND (SOLO_TEMA = 0 OR (TEMA_ARRANQUE IS NOT NULL AND TODO_EL_CLUB = 1)));

-- Comprobación: las columnas existen; los festivos que ya había quedan sin tema y como festivos normales.
SELECT ID, NOMBRE, FECHA_INICIO, FECHA_FIN, TODO_EL_CLUB, TEMA_ARRANQUE, SOLO_TEMA
FROM PERIODOS_FESTIVOS
ORDER BY FECHA_INICIO;
