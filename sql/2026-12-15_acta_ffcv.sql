-- ============================================================================
-- Importar el acta oficial de la FFCV de un partido del Primer Equipo
--
-- Qué hace:
--   1. JUGADORES.CODIGO_FFCV: el código de jugador de la FFCV ("codjugador" del acta).
--      Se rellena la primera vez que el panel empareja a un jugador del acta con su ficha;
--      a partir de ahí, el emparejamiento es automático.
--   2. PARTIDOS.CODACTA_FFCV: el código del acta ("codacta") importada en ese partido, y
--      FECHA_ACTA_FFCV, cuándo se importó. Un acta solo puede estar en un partido.
--   3. PARTIDO_LIVE_EVENTOS:
--      - USUARIO_APP_ID admite NULL: los eventos del acta los crea el panel, no una cuenta de la app;
--      - ORIGEN distingue los del directo ('DIRECTO') de los del acta ('ACTA_FFCV').
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit que añade la importación del acta.
-- ============================================================================

-- 1) Código FFCV del jugador
ALTER TABLE JUGADORES ADD (CODIGO_FFCV VARCHAR2(20) NULL);
CREATE UNIQUE INDEX UQ_JUGADORES_CODIGO_FFCV ON JUGADORES (CODIGO_FFCV);

-- 2) Acta importada en el partido
ALTER TABLE PARTIDOS ADD (CODACTA_FFCV VARCHAR2(20) NULL, FECHA_ACTA_FFCV TIMESTAMP NULL);
CREATE UNIQUE INDEX UQ_PARTIDOS_CODACTA_FFCV ON PARTIDOS (CODACTA_FFCV);

-- 3) Eventos del acta
--    Si Oracle responde ORA-01451 en el MODIFY, la columna ya admitía NULL: se puede ignorar.
ALTER TABLE PARTIDO_LIVE_EVENTOS MODIFY (USUARIO_APP_ID NULL);
ALTER TABLE PARTIDO_LIVE_EVENTOS ADD (ORIGEN VARCHAR2(10) DEFAULT 'DIRECTO' NOT NULL);
ALTER TABLE PARTIDO_LIVE_EVENTOS ADD CONSTRAINT CK_LIVE_EVENTOS_ORIGEN CHECK (ORIGEN IN ('DIRECTO', 'ACTA_FFCV'));

-- 4) Comprobación
SELECT TABLE_NAME, COLUMN_NAME, NULLABLE, DATA_DEFAULT
FROM   ALL_TAB_COLUMNS
WHERE  OWNER = 'SYSTEM'
AND    ((TABLE_NAME = 'JUGADORES' AND COLUMN_NAME = 'CODIGO_FFCV')
     OR (TABLE_NAME = 'PARTIDOS' AND COLUMN_NAME IN ('CODACTA_FFCV', 'FECHA_ACTA_FFCV'))
     OR (TABLE_NAME = 'PARTIDO_LIVE_EVENTOS' AND COLUMN_NAME IN ('USUARIO_APP_ID', 'ORIGEN')))
ORDER  BY TABLE_NAME, COLUMN_NAME;

-- Para deshacerlo (solo si hiciera falta y no hay eventos del acta con USUARIO_APP_ID NULL):
--   ALTER TABLE PARTIDO_LIVE_EVENTOS DROP CONSTRAINT CK_LIVE_EVENTOS_ORIGEN;
--   ALTER TABLE PARTIDO_LIVE_EVENTOS DROP (ORIGEN);
--   ALTER TABLE PARTIDO_LIVE_EVENTOS MODIFY (USUARIO_APP_ID NOT NULL);
--   DROP INDEX UQ_PARTIDOS_CODACTA_FFCV;
--   ALTER TABLE PARTIDOS DROP (CODACTA_FFCV, FECHA_ACTA_FFCV);
--   DROP INDEX UQ_JUGADORES_CODIGO_FFCV;
--   ALTER TABLE JUGADORES DROP (CODIGO_FFCV);
