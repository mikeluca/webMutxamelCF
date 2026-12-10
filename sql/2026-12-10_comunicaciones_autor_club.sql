-- ============================================================================
-- Avisos firmados por el club: COMUNICACIONES.USUARIO_AUTOR_ID admite NULL.
--
-- Qué hace:
--   * Un aviso automático del club (por ahora, el de los periodos festivos) se guarda sin
--     autor (USUARIO_AUTOR_ID = NULL) y la app lo muestra como "Mutxamel CF".
--   * La clave ajena hacia USUARIOS_APP no cambia: si hay autor, sigue siendo una cuenta válida.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO.
-- ============================================================================

-- 1) Cómo está ahora la columna: NULLABLE = 'N' (obligatoria) o 'Y' (ya admite NULL)
SELECT COLUMN_NAME, NULLABLE
FROM   ALL_TAB_COLUMNS
WHERE  OWNER = 'SYSTEM' AND TABLE_NAME = 'COMUNICACIONES' AND COLUMN_NAME = 'USUARIO_AUTOR_ID';

-- 2) Solo si el paso 1 ha dado NULLABLE = 'N'. Si ya era 'Y', Oracle responde
--    ORA-01451 ("la columna ya admite nulos"): no pasa nada, se puede ignorar.
ALTER TABLE COMUNICACIONES MODIFY (USUARIO_AUTOR_ID NULL);

-- 3) Comprobación: NULLABLE = 'Y'
SELECT COLUMN_NAME, NULLABLE
FROM   ALL_TAB_COLUMNS
WHERE  OWNER = 'SYSTEM' AND TABLE_NAME = 'COMUNICACIONES' AND COLUMN_NAME = 'USUARIO_AUTOR_ID';

-- Para deshacerlo (solo si no hay ya avisos del club sin autor):
--   ALTER TABLE COMUNICACIONES MODIFY (USUARIO_AUTOR_ID NOT NULL);
