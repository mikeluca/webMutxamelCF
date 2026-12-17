-- Versión para H2 de sql/2026-12-22_entrenamientos_observaciones.sql (ya aplicado en DEV y PRO).
-- Como horarios_hora_fin.sql: cada test crea su HORARIOS_ENTRENAMIENTO / SESIONES_ENTRENAMIENTO reducida antes de
-- EsquemaH2.crear, así que la columna se añade solo si la tabla existe. HORARIOS_BORRADOR la lleva en su CREATE.

ALTER TABLE IF EXISTS HORARIOS_ENTRENAMIENTO ADD COLUMN IF NOT EXISTS OBSERVACIONES VARCHAR2(500 CHAR) NULL;
ALTER TABLE IF EXISTS SESIONES_ENTRENAMIENTO ADD COLUMN IF NOT EXISTS OBSERVACIONES VARCHAR2(500 CHAR) NULL;
