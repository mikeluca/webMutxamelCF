-- ============================================================================
-- Gestión de horarios de entrenamiento: hora de fin y aviso de cambio de horario
--
-- Qué hace:
--   * HORARIOS_ENTRENAMIENTO.HORA_FIN: hora de fin del entrenamiento ("HH:mm"), opcional.
--     Los horarios que ya existen se quedan sin hora de fin hasta que coordinación la ponga.
--   * SESIONES_ENTRENAMIENTO.HORA_FIN: la hora de fin de cada sesión (copiada del horario al generarla).
--   * HORARIO_AVISOS_PENDIENTES: un registro por equipo con horario cambiado y aviso aún sin enviar.
--     El aviso sale unos minutos después del último cambio, para mandar uno solo con el horario completo.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- ANTES de desplegar el commit de la gestión de horarios. Solo añade columnas NULL y una tabla nueva:
-- el código anterior sigue funcionando.
-- ============================================================================

ALTER TABLE HORARIOS_ENTRENAMIENTO ADD (HORA_FIN VARCHAR2(10) NULL);
ALTER TABLE SESIONES_ENTRENAMIENTO ADD (HORA_FIN VARCHAR2(10) NULL);

CREATE TABLE HORARIO_AVISOS_PENDIENTES (
    EQUIPO_ID             NUMBER NOT NULL,
    FECHA_ULTIMO_CAMBIO   TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT PK_HORARIO_AVISOS_PEND PRIMARY KEY (EQUIPO_ID),
    CONSTRAINT FK_HORARIO_AVISOS_EQUIPO FOREIGN KEY (EQUIPO_ID) REFERENCES EQUIPO(ID) ON DELETE CASCADE
);
GRANT SELECT, INSERT, UPDATE, DELETE ON HORARIO_AVISOS_PENDIENTES TO USER_WEB;
CREATE SYNONYM USER_WEB.HORARIO_AVISOS_PENDIENTES FOR SYSTEM.HORARIO_AVISOS_PENDIENTES;

-- Comprobación: las dos columnas nuevas (NULLABLE = 'Y') y la tabla vacía
SELECT TABLE_NAME, COLUMN_NAME, NULLABLE
FROM USER_TAB_COLUMNS
WHERE COLUMN_NAME = 'HORA_FIN' AND TABLE_NAME IN ('HORARIOS_ENTRENAMIENTO', 'SESIONES_ENTRENAMIENTO');
SELECT COUNT(*) AS FILAS FROM HORARIO_AVISOS_PENDIENTES;

-- Para deshacerlo (solo si hiciera falta):
--   DROP SYNONYM USER_WEB.HORARIO_AVISOS_PENDIENTES;
--   DROP TABLE HORARIO_AVISOS_PENDIENTES;
--   ALTER TABLE SESIONES_ENTRENAMIENTO DROP COLUMN HORA_FIN;
--   ALTER TABLE HORARIOS_ENTRENAMIENTO DROP COLUMN HORA_FIN;
