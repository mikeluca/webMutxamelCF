-- Versión para H2 de sql/2026-12-23_horarios_zona.sql (ya aplicado en DEV y PRO). Como entrenamientos_observaciones.sql:
-- la columna se añade a HORARIOS_ENTRENAMIENTO solo si existe; HORARIOS_BORRADOR la lleva en su CREATE.

ALTER TABLE IF EXISTS HORARIOS_ENTRENAMIENTO ADD COLUMN IF NOT EXISTS ZONA VARCHAR2(20) NULL;
