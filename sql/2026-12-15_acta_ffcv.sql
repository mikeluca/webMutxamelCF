-- ============================================================================
-- Importar el acta oficial de la FFCV de un partido del Primer Equipo.
--
-- Qué hace:
--   * JUGADORES.CODIGO_FFCV: el código del jugador en la FFCV (único). Se rellena solo, al confirmar
--     una importación de acta, con los jugadores que el panel empareja.
--   * PARTIDOS.CODACTA_FFCV (único) y FECHA_ACTA_FFCV: qué acta tiene el partido y cuándo se importó.
--   * PARTIDO_LIVE_EVENTOS.USUARIO_APP_ID admite NULL: los eventos del acta no los registra nadie de la app.
--   * PARTIDO_LIVE_EVENTOS.ORIGEN: 'DIRECTO' (los de la retransmisión, por defecto) o 'ACTA_FFCV'.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO.
-- ============================================================================

ALTER TABLE JUGADORES ADD (CODIGO_FFCV NUMBER NULL);
ALTER TABLE JUGADORES ADD CONSTRAINT UQ_JUGADORES_CODIGO_FFCV UNIQUE (CODIGO_FFCV);

ALTER TABLE PARTIDOS ADD (CODACTA_FFCV NUMBER NULL, FECHA_ACTA_FFCV TIMESTAMP NULL);
ALTER TABLE PARTIDOS ADD CONSTRAINT UQ_PARTIDOS_CODACTA_FFCV UNIQUE (CODACTA_FFCV);

-- Si responde ORA-01451 (la columna ya admite nulos), se puede ignorar.
ALTER TABLE PARTIDO_LIVE_EVENTOS MODIFY (USUARIO_APP_ID NULL);

ALTER TABLE PARTIDO_LIVE_EVENTOS ADD (ORIGEN VARCHAR2(12) DEFAULT 'DIRECTO' NOT NULL);
ALTER TABLE PARTIDO_LIVE_EVENTOS ADD CONSTRAINT CK_LIVE_EVENTOS_ORIGEN CHECK (ORIGEN IN ('DIRECTO', 'ACTA_FFCV'));

-- Comprobación
SELECT TABLE_NAME, COLUMN_NAME, NULLABLE FROM ALL_TAB_COLUMNS
WHERE OWNER = 'SYSTEM' AND ((TABLE_NAME = 'JUGADORES' AND COLUMN_NAME = 'CODIGO_FFCV')
   OR (TABLE_NAME = 'PARTIDOS' AND COLUMN_NAME IN ('CODACTA_FFCV', 'FECHA_ACTA_FFCV'))
   OR (TABLE_NAME = 'PARTIDO_LIVE_EVENTOS' AND COLUMN_NAME IN ('USUARIO_APP_ID', 'ORIGEN')));
