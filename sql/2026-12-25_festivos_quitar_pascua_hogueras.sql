-- Se retiran los temas de arranque PASCUA y HOGUERAS. Quedan siete.
-- Ejecutar como SYSTEM ANTES de desplegar el backend que ya no los conoce.
-- EJECUTADO en DEV y PRO (SYSTEM), ya antes del despliegue del backend que no conoce PASCUA ni HOGUERAS.

-- 1. Antes de nada: qué periodos los usan (lo normal es que no salga ninguno).
SELECT ID, NOMBRE, FECHA_INICIO, FECHA_FIN, TEMA_ARRANQUE, SOLO_TEMA
FROM PERIODOS_FESTIVOS
WHERE TEMA_ARRANQUE IN ('PASCUA', 'HOGUERAS');

-- 2. Los "solo tema" de esos temas se borran: sin tema no sirven para nada y nunca quitaron entrenamientos.
DELETE FROM PERIODOS_FESTIVOS
WHERE SOLO_TEMA = 1 AND TEMA_ARRANQUE IN ('PASCUA', 'HOGUERAS');

-- 3. Los festivos normales se conservan (siguen quitando entrenamientos), pero sin tema.
UPDATE PERIODOS_FESTIVOS
SET TEMA_ARRANQUE = NULL, FECHA_MODIFICACION = SYSTIMESTAMP
WHERE TEMA_ARRANQUE IN ('PASCUA', 'HOGUERAS');

COMMIT;

-- 4. El CHECK, con los siete temas que quedan.
ALTER TABLE PERIODOS_FESTIVOS DROP CONSTRAINT CK_FESTIVO_TEMA;

ALTER TABLE PERIODOS_FESTIVOS ADD CONSTRAINT CK_FESTIVO_TEMA
    CHECK (TEMA_ARRANQUE IS NULL OR TEMA_ARRANQUE IN (
        'NAVIDAD', 'ANO_NUEVO', 'REYES', 'VERANO',
        'DIA_COMUNITAT', 'MOROS_CRISTIANS', 'CANCER_MAMA'));

-- 5. Comprobación: tiene que dar 0.
SELECT COUNT(*) AS QUEDAN
FROM PERIODOS_FESTIVOS
WHERE TEMA_ARRANQUE IN ('PASCUA', 'HOGUERAS');
