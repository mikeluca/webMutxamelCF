-- Versión para H2 de sql/2026-12-18_usuarios_panel.sql (ya aplicado en DEV y PRO): la columna USUARIOS.ACTIVO.
-- La tabla USUARIOS no forma parte del esquema compartido: cada test que la necesita crea la suya antes de llamar
-- a EsquemaH2.crear, así que la columna se añade solo si la tabla existe (y si no la tenía ya).

ALTER TABLE IF EXISTS USUARIOS ADD COLUMN IF NOT EXISTS ACTIVO NUMBER(1) DEFAULT 1 NOT NULL;
