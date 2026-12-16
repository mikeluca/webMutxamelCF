-- ============================================================================
-- Horarios en borrador: marcar qué filas se han tocado en el panel
--
-- Qué hace:
--   * HORARIOS_BORRADOR.EDITADO: 0 en las filas copiadas de lo publicado que nadie ha tocado en el panel,
--     1 en las que se han guardado, borrado o recuperado en el borrador (y en las nuevas).
--     Así, si coordinación cambia desde la app un horario que el borrador solo había copiado, el borrador
--     no lo trata como un cambio suyo ni lo deshace al cargar.
--   * Las filas que ya hay se quedan con 0: si hay un borrador a medias, sus filas se verán como «sin cambios»
--     hasta que se vuelvan a tocar. Lo más limpio es descartar ese borrador antes de ejecutar esto.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit que lo usa. El código anterior sigue funcionando (columna con valor por defecto).
-- ============================================================================

ALTER TABLE HORARIOS_BORRADOR ADD (EDITADO NUMBER(1) DEFAULT 0 NOT NULL);
ALTER TABLE HORARIOS_BORRADOR ADD CONSTRAINT CK_HOR_BORRADOR_EDITADO CHECK (EDITADO IN (0, 1));

-- Las filas nuevas del borrador (sin horario publicado) siempre son cambios del panel
UPDATE HORARIOS_BORRADOR SET EDITADO = 1 WHERE HORARIO_ID IS NULL OR BORRADO = 1;
COMMIT;

-- Comprobación
SELECT EDITADO, COUNT(*) FROM HORARIOS_BORRADOR GROUP BY EDITADO;

-- Para deshacerlo (solo si hiciera falta):
--   ALTER TABLE HORARIOS_BORRADOR DROP CONSTRAINT CK_HOR_BORRADOR_EDITADO;
--   ALTER TABLE HORARIOS_BORRADOR DROP COLUMN EDITADO;
