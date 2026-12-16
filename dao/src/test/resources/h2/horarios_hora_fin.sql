-- Versión para H2 de sql/2026-12-19_horarios_hora_fin.sql (ya aplicado en DEV y PRO).
-- HORARIOS_ENTRENAMIENTO y SESIONES_ENTRENAMIENTO no forman parte del esquema compartido: cada test que las necesita
-- crea la suya antes de llamar a EsquemaH2.crear, así que HORA_FIN se añade solo si la tabla existe. La tabla de avisos
-- pendientes va sin FK (los tests no crean EQUIPO completa).

ALTER TABLE IF EXISTS HORARIOS_ENTRENAMIENTO ADD COLUMN IF NOT EXISTS HORA_FIN VARCHAR2(10) NULL;
ALTER TABLE IF EXISTS SESIONES_ENTRENAMIENTO ADD COLUMN IF NOT EXISTS HORA_FIN VARCHAR2(10) NULL;

CREATE TABLE IF NOT EXISTS HORARIO_AVISOS_PENDIENTES (
    EQUIPO_ID           NUMBER NOT NULL,
    FECHA_ULTIMO_CAMBIO TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT PK_HORARIO_AVISOS_PEND PRIMARY KEY (EQUIPO_ID)
);
