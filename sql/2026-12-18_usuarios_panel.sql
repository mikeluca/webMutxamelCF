-- ============================================================================
-- Usuarios del panel web: oficina, admin y super
--
-- Qué hace:
--   1. Añade USUARIOS.ACTIVO: con 0, el usuario no puede entrar en el panel.
--   2. Crea (o actualiza, si ya existen) los tres usuarios:
--        oficina -> rol OFICINA (Administración Económica menos Temporadas, y Noticias)
--        admin   -> rol ADMIN   (Administración Deportiva menos Nueva temporada,
--                                Calendario/Resultados y Noticias)
--        super   -> rol SUPER   (todo)
--      Contraseña igual que el usuario, cifrada con BCrypt (la decisión es tuya; ver nota final).
--   3. Desactiva el resto de usuarios del panel. No se borran, por si hay que consultarlos.
--
-- Ejecutar con el usuario propietario del esquema (SYSTEM), primero en DEV y luego en PRO,
-- y desplegar el backend nuevo justo después: hasta que no se despliegue, el rol OFICINA
-- no existe en el código.
-- ============================================================================

-- 0) Cómo está ahora (anota el resultado por si hay que volver atrás)
SELECT USUARIO, ROL FROM USUARIOS ORDER BY USUARIO;

-- 1) Columna ACTIVO
ALTER TABLE USUARIOS ADD (ACTIVO NUMBER(1) DEFAULT 1 NOT NULL);
ALTER TABLE USUARIOS ADD CONSTRAINT CK_USUARIOS_ACTIVO CHECK (ACTIVO IN (0, 1));

-- 2) Los tres usuarios (MERGE: si ya existe, se actualizan su contraseña, su rol y ACTIVO)
MERGE INTO USUARIOS U
USING (
    SELECT 'oficina' AS USUARIO, '$2a$10$FRgUzAB0SPKp1F5/LTl8pu8LA4qbCPcb9V1O.umwou8ws7vTLEgBC' AS PASSWORD, 'OFICINA' AS ROL FROM DUAL
    UNION ALL
    SELECT 'admin',   '$2a$10$sS5nw4Zh5NNgJax5YaEK8uVQle4Dg37qprWxOTEuxJjSvOvOuuBV.', 'ADMIN' FROM DUAL
    UNION ALL
    SELECT 'super',   '$2a$10$t9EkZZPZmgXYRF06NiSqkuzTm/w1NVG832mb2k9zXpOTbAL7kVNTa', 'SUPER' FROM DUAL
) N
ON (U.USUARIO = N.USUARIO)
WHEN MATCHED THEN
    UPDATE SET U.PASSWORD = N.PASSWORD, U.ROL = N.ROL, U.ACTIVO = 1
WHEN NOT MATCHED THEN
    INSERT (USUARIO, PASSWORD, ROL, ACTIVO) VALUES (N.USUARIO, N.PASSWORD, N.ROL, 1);

-- 3) El resto, desactivados
UPDATE USUARIOS SET ACTIVO = 0 WHERE USUARIO NOT IN ('oficina', 'admin', 'super');

-- 4) Comprobación: oficina, admin y super activos; el resto con ACTIVO = 0
SELECT USUARIO, ROL, ACTIVO FROM USUARIOS ORDER BY ACTIVO DESC, USUARIO;

COMMIT;

-- Si al ejecutar el paso 2 Oracle se queja de la longitud de ROL o de otra columna
-- obligatoria, para y pásame el error y el resultado de:
--   SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, NULLABLE FROM ALL_TAB_COLUMNS
--   WHERE OWNER = 'SYSTEM' AND TABLE_NAME = 'USUARIOS';
--
-- Para volver a activar un usuario antiguo:
--   UPDATE USUARIOS SET ACTIVO = 1 WHERE USUARIO = '...'; COMMIT;
--
-- NOTA: las contraseñas son iguales al nombre de usuario por decisión expresa. Para cambiar
-- una, genera su hash BCrypt (te lo preparo yo) y:
--   UPDATE USUARIOS SET PASSWORD = '<hash>' WHERE USUARIO = '...'; COMMIT;
