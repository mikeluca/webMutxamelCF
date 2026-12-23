# Temas de la app

Un tema pone adornos en la pantalla de arranque de la app (1.0.19 o posterior) durante unas fechas. `GET /api/public/app/version` devuelve el de hoy como `temaArranque` (o `null`).

Los temas **no son festivos**: no dependen de la temporada, de las categorías ni de los entrenamientos, y no avisan a nadie.

## Datos

Tabla `TEMAS_APP` (SQL `2026-12-27_temas_app.sql`, que copia los temas que había en `PERIODOS_FESTIVOS` y borra los «solo tema»; `2026-12-28_festivos_quitar_columnas_tema.sql` quita las columnas viejas). Campos: `NOMBRE` (obligatorio, máx. 100), `TEMA` (uno de los siete valores de `TemaArranque`), `FECHA_INICIO` y `FECHA_FIN` (ambas incluidas, máx. 120 días).

| Valor | Etiqueta |
|---|---|
| `NAVIDAD` | Navidad |
| `ANO_NUEVO` | Año Nuevo |
| `REYES` | Día de Reyes |
| `VERANO` | Verano |
| `DIA_COMUNITAT` | Día de la Comunitat Valenciana (9 d'Octubre) |
| `MOROS_CRISTIANS` | Festes de Moros i Cristians |
| `CANCER_MAMA` | Día del cáncer de mama |

## Tema de hoy

Zona `Europe/Madrid`. Si se solapan varios, gana el que **empieza más tarde** y, a igualdad, el de **mayor ID**. Un tema con un valor que ya no existe se salta (y se avisa en el log). `TemaAppService.temaActivoHoy()` lo guarda en memoria hasta 5 minutos (nunca más allá de medianoche); crear, editar o borrar un tema vacía la caché. Para forzar uno en DEV: `app.tema-arranque.forzado` (`APP_TEMA_ARRANQUE_FORZADO`).

## API de la app (solo ADMIN_APP; el resto, 403)

| Método y ruta | Qué hace |
|---|---|
| `GET /api/app/admin/temas` | `{ temas: [...], activoHoy }`: la lista por fecha (con `estado` ACTIVO/PROXIMO/PASADO, `oculto` y `ganaHoy`) y el tema que sale hoy con el ID del tema que gana. |
| `POST /api/app/admin/temas` | Crea (201). Cuerpo `{ nombre, tema, fechaInicio, fechaFin }`. |
| `PUT /api/app/admin/temas/{id}` | Edita (200). |
| `DELETE /api/app/admin/temas/{id}` | Borra (204). |

400 con el motivo si falta el nombre o el tema, el tema no existe, las fechas son incorrectas o duran más de 120 días.

## Panel

Administración General → Temas (`/admin/temas`), **solo SUPER** (ADMIN recibe 403). Lista con activo / próximo / pasado, avisa de los temas que otro tapa todos sus días y muestra «Tema de la app hoy: …». Borrar pide confirmación.
