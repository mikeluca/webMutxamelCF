-- ============================================================================
-- Goles de penalti en los eventos del partido
--
-- Qué hace:
--   * PARTIDO_LIVE_EVENTOS.PENALTI: 1 si el gol fue de penalti, para mostrar "(p)" en la
--     ficha del partido y la "P" en la barra de momentos. Por ahora lo rellena la importación
--     del acta de la FFCV; los goles ya existentes quedan con 0.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit que lo usa.
-- ============================================================================

ALTER TABLE PARTIDO_LIVE_EVENTOS ADD (PENALTI NUMBER(1) DEFAULT 0 NOT NULL);
ALTER TABLE PARTIDO_LIVE_EVENTOS ADD CONSTRAINT CK_LIVE_EVENTOS_PENALTI CHECK (PENALTI IN (0, 1));

-- Comprobación: todo a 0
SELECT PENALTI, COUNT(*) FROM PARTIDO_LIVE_EVENTOS GROUP BY PENALTI;

-- Para deshacerlo:
--   ALTER TABLE PARTIDO_LIVE_EVENTOS DROP CONSTRAINT CK_LIVE_EVENTOS_PENALTI;
--   ALTER TABLE PARTIDO_LIVE_EVENTOS DROP (PENALTI);
