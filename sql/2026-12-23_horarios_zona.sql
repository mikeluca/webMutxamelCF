-- ============================================================================
-- Horarios de entrenamiento: zona del campo (Els Oms Fútbol)
--
-- Qué hace:
--   * HORARIOS_ENTRENAMIENTO.ZONA y HORARIOS_BORRADOR.ZONA: en qué parte del campo de fútbol de Els Oms entrena el
--     equipo: CAMPO_ENTERO, MITAD_1 o MITAD_2. NULL si no se indica o si el lugar es otro.
--     Solo sirve para pintar el cuadrante del panel y de la app (no controla coincidencias entre equipos).
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit que lo usa. Solo añade columnas NULL: el código anterior sigue funcionando.
-- ============================================================================

ALTER TABLE HORARIOS_ENTRENAMIENTO ADD (ZONA VARCHAR2(20) NULL);
ALTER TABLE HORARIOS_ENTRENAMIENTO ADD CONSTRAINT CK_HORARIOS_ENTRENO_ZONA
    CHECK (ZONA IS NULL OR ZONA IN ('CAMPO_ENTERO', 'MITAD_1', 'MITAD_2'));

ALTER TABLE HORARIOS_BORRADOR ADD (ZONA VARCHAR2(20) NULL);
ALTER TABLE HORARIOS_BORRADOR ADD CONSTRAINT CK_HOR_BORRADOR_ZONA
    CHECK (ZONA IS NULL OR ZONA IN ('CAMPO_ENTERO', 'MITAD_1', 'MITAD_2'));

-- Comprobación: dos columnas nuevas, NULLABLE = 'Y'
SELECT TABLE_NAME, COLUMN_NAME, NULLABLE
FROM USER_TAB_COLUMNS
WHERE COLUMN_NAME = 'ZONA' AND TABLE_NAME IN ('HORARIOS_ENTRENAMIENTO', 'HORARIOS_BORRADOR');

-- Para deshacerlo (solo si hiciera falta):
--   ALTER TABLE HORARIOS_BORRADOR DROP CONSTRAINT CK_HOR_BORRADOR_ZONA;
--   ALTER TABLE HORARIOS_BORRADOR DROP COLUMN ZONA;
--   ALTER TABLE HORARIOS_ENTRENAMIENTO DROP CONSTRAINT CK_HORARIOS_ENTRENO_ZONA;
--   ALTER TABLE HORARIOS_ENTRENAMIENTO DROP COLUMN ZONA;
