# Periodos festivos

Navidad, Semana Santa, fiestas locales…: en esas fechas **el horario semanal no genera entrenamientos**. Los entrenamientos
**sueltos** (sin horario) que cree un entrenador sí se permiten. SQL: `sql/2026-12-09_periodos_festivos.sql`
(`PERIODOS_FESTIVOS` y `PERIODOS_FESTIVOS_CATEGORIA`, ya ejecutado en DEV y PRO).

## Quién lo gestiona

- **Coordinadores y ADMIN_APP** desde la app (`/api/app/periodos-festivos`), y **SUPER y ADMIN** desde el panel web
  (Administración Deportiva → Festivos, `/admin/festivos`). Se guarda quién lo creó: `CREADO_POR_USUARIO_APP_ID` (app) o
  `CREADO_POR_PANEL` (el usuario web).
- Los entrenadores, jugadores y familias **solo ven** los festivos de su equipo en el calendario.

## Modelo y reglas

- Fechas de inicio y fin **incluidas**. Siempre de una temporada (por defecto, la activa).
- `todoElClub = true`: afecta a todos los equipos. Con `false`, solo a los equipos cuya `EQUIPO.CATEGORIA` esté en la lista.
- Validaciones (400 con el mensaje): nombre obligatorio (máx. 100); fin ≥ inicio; **dentro de la temporada**; **como mucho 90 días**;
  con `todoElClub = false`, al menos una categoría y todas existentes en `CATEGORIAS_EDAD`.
- Los periodos **se pueden solapar**: un día es festivo si cae en cualquiera.

## Qué pasa con los entrenamientos

| Situación | Qué hace |
| --- | --- |
| **Generación** (`generarSesiones`, el job mensual y al crear/editar un horario) | Salta las fechas festivas del equipo. Los festivos se piden de una vez para todo el rango. |
| **Crear o ampliar un festivo** | Con las sesiones **generadas por horario** (`HORARIO_ID` no nulo, `PROGRAMADA`), desde hoy, de los equipos afectados: **sin actividad → se borran**; **con actividad → se cancelan** con motivo `Festivo: <nombre>`. Las **sueltas** (`HORARIO_ID` nulo) y las ya canceladas **no se tocan nunca**. |
| **Borrar o acortar un festivo** | Se vuelven a generar los entrenamientos de las fechas que quedan libres, desde hoy hasta la ventana de generación (2 meses y fin de temporada). Se saltan las fechas que ya tienen sesión (programada **o cancelada**) y las que siguen siendo festivas por otro periodo. |
| **Editar un festivo** | Las fechas (o equipos) que entran se tratan como al crear; las que salen, como al borrar. |
| **Sesión suelta en festivo** | Se permite. `POST /api/app/sesiones-entrenamiento` responde `enFestivo: "Navidad"` para que la app pida confirmación; el servidor no lo bloquea. |

**Actividad** de una sesión: alguna falta justificada, la lista revisada, el aviso de lista enviado, o alguna asistencia distinta de
`PRESENTE` (el estado con el que se crea cada una). Al cancelar por festivo se conservan las justificaciones y, como al cancelar a
mano, se quita el `ENTRENAMIENTO` automático.

**Atención:** una sesión cancelada por festivo (por tener actividad) **sigue cancelada** si luego se borra el festivo: la clave única
`HORARIO_ID + FECHA` impide crear otra ese día. Si hace falta, se crea un entrenamiento suelto.

### Aviso

> **Lo firma el club.** El aviso se guarda sin autor (`COMUNICACIONES.USUARIO_AUTOR_ID` NULL, `sql/2026-12-10_comunicaciones_autor_club.sql`), sea quien sea quien creó el festivo y tanto desde la app como desde el panel. La app lo muestra como "Mutxamel CF" (ver [api-app-comunicaciones-club.md](api-app-comunicaciones-club.md)).

Al crear o ampliar un festivo, si alguna sesión quitada era **en los próximos 7 días**, se avisa a los jugadores y familias de ese equipo:
**una sola notificación por equipo** (no una por sesión), por el mismo canal que la cancelación de una sesión y en el idioma de cada
usuario (es, ca, en): «No hay entrenamiento de Alevín A del 22/12 al 06/01 (Navidad)» o «…el 08/12 (Inmaculada)». Las de más de 7 días se
quitan sin avisar. Se envía **después del commit**.

Todo el efecto de un periodo va en **una transacción**.

### Resumen de la operación

Crear, editar y borrar devuelven:

```json
{
  "periodo": { "id": 7, "temporadaId": 5, "nombre": "Navidad", "fechaInicio": "2026-12-22", "fechaFin": "2027-01-06",
               "dias": 16, "todoElClub": true, "categorias": [] },
  "resumen": { "sesionesBorradas": 32, "sesionesCanceladas": 2, "equiposAvisados": 5, "sesionesRegeneradas": 0 }
}
```

`periodo` es `null` al borrar. El panel lo enseña como mensaje; la app, en un diálogo.

## API de la app (solo `esCoordinadorOAdmin`; el resto, 403)

| Método y ruta | Qué hace |
| --- | --- |
| `GET /api/app/periodos-festivos?temporadaId=&incluirSoloTema=` | Lista de la temporada (por defecto, la activa), por fecha. `incluirSoloTema` (por defecto `false`): con `true` salen también los periodos «solo tema» (`soloTema: true`); lo manda la app 1.0.19 o posterior. |
| `POST /api/app/periodos-festivos` | Crea (201). Cuerpo: `{ nombre, fechaInicio, fechaFin, todoElClub, categorias: [], temporadaId? }`. |
| `PUT /api/app/periodos-festivos/{id}` | Edita (200). La temporada no cambia. |
| `DELETE /api/app/periodos-festivos/{id}` | Borra (**200** con el resumen, no 204). |
| `GET /api/app/categorias-edad` | Las categorías en el orden del club (cualquier cuenta con sesión), para el formulario. |

Los errores llevan el mensaje en el cuerpo (texto): 400 por validación, 403 sin permiso.

## Calendario (todas las cuentas)

`GET /api/app/calendario?equipoId=&desde=&hasta=[&jugadorId=]` devuelve, además de `sesiones` y `partidos`:

- `festivos`: `[{ nombre, fechaInicio, fechaFin }]`, los festivos **del equipo** que tocan el rango (el periodo entero, aunque empiece antes o
  acabe después), para pintarlos.
- `puedeGestionarHorario`: `true` solo para coordinador y ADMIN_APP (ver [api-app-horarios-entrenamiento.md](api-app-horarios-entrenamiento.md)).

`GET /api/app/sesiones-entrenamiento` sigue devolviendo **solo la lista de sesiones** (para no romper las versiones de la app que la leen
como una lista); los festivos viajan por el calendario combinado.

## Panel web: Administración Deportiva → Festivos

- Lista de la temporada (selector de temporada): nombre, fechas, días, «Todo el club» o las categorías, editar y borrar.
- Formulario con nombre, inicio, fin, «Todo el club» y, si no, casillas de categorías en el orden del club.
- El resultado de guardar o borrar sale como mensaje (el mismo resumen).
- **Borrar** pide confirmación: «Se volverán a generar los entrenamientos de esas fechas».
- **Copiar de la temporada anterior**: propone los periodos de la anterior con las fechas **movidas un año**, para revisarlos y guardarlos
  uno a uno; **no guarda nada solo**. La Semana Santa cambia de fecha cada año: la pantalla lo avisa.
- Solo SUPER y ADMIN.

## Nueva temporada

El cierre de temporada copia los horarios (desactivados) pero **no copia los festivos**: se hace con «Copiar de la temporada anterior».

## Tema de arranque de la app («Tema de la app»)

SQL: `sql/2026-12-24_festivos_tema_arranque.sql` (ejecutar como SYSTEM **antes** de desplegar: el código lee las columnas nuevas) y `sql/2026-12-25_festivos_quitar_pascua_hogueras.sql` (retira `PASCUA` y `HOGUERAS`; también **antes** de desplegar; ejecutado en DEV el 22/12/2026, pendiente en PRO).

Un periodo de **Todo el club** puede llevar un tema. Mientras dura, `GET /api/public/app/version` devuelve `temaArranque` y la app (1.0.19 o posterior) pinta los adornos de esa época en la pantalla de arranque. Las fechas las marca quien crea los festivos; no hay nada fijo en el código.

| Valor | En el panel |
|---|---|
| `NAVIDAD` | Navidad |
| `ANO_NUEVO` | Año Nuevo |
| `REYES` | Día de Reyes |
| `VERANO` | Verano |
| `DIA_COMUNITAT` | Día de la Comunitat Valenciana (9 d'Octubre) |
| `MOROS_CRISTIANS` | Festes de Moros i Cristians |
| `CANCER_MAMA` | Día del cáncer de mama |

- Columnas: `PERIODOS_FESTIVOS.TEMA_ARRANQUE` (NULL = sin tema, con CHECK de los siete valores) y `SOLO_TEMA` (0/1).
- **Tema activo en una fecha:** periodos con `TODO_EL_CLUB = 1` y tema, normales o «solo tema», con la fecha entre inicio y fin (incluidos), de **cualquier temporada** (el verano puede caer entre dos temporadas). Si se solapan, gana el de `FECHA_INICIO` más reciente y, a igualdad, el de mayor ID (un Año Nuevo 31/12–01/01 dentro de la Navidad 22/12–06/01 gana esos días).
- **Reglas al guardar** (panel y API de la app): el tema solo con «Todo el club» («El tema de arranque solo se puede poner en festivos de todo el club.»); «Solo tema» necesita tema («Un periodo solo de tema necesita un tema de arranque.»); un valor desconocido (también `PASCUA` y `HOGUERAS`, retirados) da 400. **Al leer** de la base de datos, un valor desconocido cuenta como sin tema y se avisa en el log; `obtenerTemaActivo` salta esos periodos.
- **Compatibilidad con la app 1.0.18:** no envía `temaArranque` ni `soloTema`. Al editar un festivo sin esos campos en el JSON se **conserva** lo que tenía (se distingue «no viene» de «viene a null» con `isTemaArranqueIndicado()` / `isSoloTemaIndicado()`, como la hora de fin de los horarios). Si esa app lo pasa a categorías concretas, pierde el tema (no puede tenerlo). Desde el panel y desde la 1.0.19 los dos campos siempre vienen.

### «Solo tema»

Para fechas que no son vacaciones (Día del cáncer de mama, Moros i Cristians…): el periodo **solo sirve para el tema**. No es un festivo:

- no quita ni cancela entrenamientos, ni los genera de menos (`PeriodoFestivoDaoImpl.obtenerQueAfectanAEquipo` lo excluye con `P.SOLO_TEMA = 0`, y de ahí cuelgan la generación y extensión mensual de sesiones, el aviso al crear un entrenamiento suelto en festivo y el «Festivo: nombre» del calendario);
- no envía avisos a los equipos;
- no sale como festivo en el calendario de la app ni pide confirmación al crear un entrenamiento suelto;
- el cuadrante de horarios del panel no usa los festivos, así que no le afecta.

Al editar: de **normal a solo tema** se vuelven a generar los entrenamientos que había quitado (salvo los cancelados, como al borrar un festivo); de **solo tema a normal** se quitan (como al crear uno).

**Lista de la app (Coordinación → Festivos):** `GET /api/app/periodos-festivos` solo devuelve los periodos «solo tema» con `incluirSoloTema=true`, que manda la app 1.0.19 o posterior. La 1.0.18 no conoce el parámetro, no los recibe y no los pinta como festivos. Un periodo por id lo devuelve el servicio aunque sea solo tema (quien lo pide ya tiene el id). La propuesta de «Copiar de la temporada anterior» solo existe en el panel, que sí conserva tema y solo tema; la app no la usa.

### Panel

Festivos muestra arriba «Tema de la app hoy: Navidad (festivo "Navidad", 22/12–06/01)» o «Tema de la app hoy: ninguno». El formulario lleva el desplegable «Tema de la app» (solo activo con «Todo el club») y la casilla «Solo tema» (solo activa con tema); la lista, una etiqueta con el tema y otra «Solo tema».

### Caché y pruebas

- `PeriodoFestivoService.temaActivoHoy()` calcula el tema de **hoy** (Europe/Madrid) y lo guarda en memoria hasta 5 minutos (nunca más allá de medianoche). Crear, editar o borrar un periodo vacía la caché. Si el cálculo falla, `/version` devuelve `temaArranque: null` y sigue respondiendo.
- **Forzar un tema en DEV:** propiedad `app.tema-arranque.forzado` (variable `APP_TEMA_ARRANQUE_FORZADO`), vacía por defecto. Con un valor válido (los siete de la tabla) `/version` devuelve ese y no el calculado; uno inválido se ignora (aviso en el log). **No** va en `application-prod.properties`.
