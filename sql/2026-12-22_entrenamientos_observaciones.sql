-- ============================================================================
-- Entrenamientos: observaciones (texto libre, solo para el cuerpo técnico)
--
-- Qué hace:
--   * HORARIOS_ENTRENAMIENTO.OBSERVACIONES: la nota fija del horario semanal; se copia a sus sesiones.
--   * SESIONES_ENTRENAMIENTO.OBSERVACIONES: la nota de un entrenamiento concreto (copiada del horario o propia).
--   * HORARIOS_BORRADOR.OBSERVACIONES: lo mismo en el borrador del panel.
--   Máximo 500 caracteres. Solo las ven los entrenadores del equipo, coordinación y la administración de la app.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit que lo usa. Solo añade columnas NULL: el código anterior sigue funcionando.
-- ============================================================================

ALTER TABLE HORARIOS_ENTRENAMIENTO ADD (OBSERVACIONES VARCHAR2(500 CHAR) NULL);
ALTER TABLE SESIONES_ENTRENAMIENTO ADD (OBSERVACIONES VARCHAR2(500 CHAR) NULL);
ALTER TABLE HORARIOS_BORRADOR ADD (OBSERVACIONES VARCHAR2(500 CHAR) NULL);

-- Comprobación: tres columnas nuevas, NULLABLE = 'Y'
SELECT TABLE_NAME, COLUMN_NAME, DATA_LENGTH, NULLABLE
FROM USER_TAB_COLUMNS
WHERE COLUMN_NAME = 'OBSERVACIONES'
  AND TABLE_NAME IN ('HORARIOS_ENTRENAMIENTO', 'SESIONES_ENTRENAMIENTO', 'HORARIOS_BORRADOR');

-- Para deshacerlo (solo si hiciera falta):
--   ALTER TABLE HORARIOS_BORRADOR DROP COLUMN OBSERVACIONES;
--   ALTER TABLE SESIONES_ENTRENAMIENTO DROP COLUMN OBSERVACIONES;
--   ALTER TABLE HORARIOS_ENTRENAMIENTO DROP COLUMN OBSERVACIONES;
