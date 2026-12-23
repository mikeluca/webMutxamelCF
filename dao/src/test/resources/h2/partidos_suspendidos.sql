-- Version para H2 de sql/2026-12-26_partidos_suspendidos.sql (ya aplicado en DEV y PRO). La tabla PARTIDOS no forma
-- parte del esquema compartido: las columnas se anaden solo si la tabla existe (y si no las tenia ya). Sin las
-- comprobaciones finales.

ALTER TABLE IF EXISTS PARTIDOS ADD COLUMN IF NOT EXISTS SUSPENDIDO NUMBER(1) DEFAULT 0 NOT NULL;

ALTER TABLE IF EXISTS PARTIDOS ADD COLUMN IF NOT EXISTS MOTIVO_SUSPENSION VARCHAR2(200 CHAR) NULL;

ALTER TABLE IF EXISTS PARTIDOS ADD COLUMN IF NOT EXISTS FECHA_SUSPENSION TIMESTAMP NULL;
