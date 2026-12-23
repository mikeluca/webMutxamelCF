# Periodos festivos

Navidad, Semana Santa, fiestas locales…: en esas fechas **el horario semanal no genera entrenamientos**. Los entrenamientos
**sueltos** (sin horario) que cree un entrenador sí se permiten. SQL: `sql/2026-12-09_periodos_festivos.sql`
(`PERIODOS_FESTIVOS` y `PERIODOS_FESTIVOS_CATEGORIA`, ya ejecutado en DEV y PRO).

## Quién lo gestiona

- **Solo ADMIN_APP** desde la app (`/api/app/periodos-festivos`; un coordinador recibe **403** «Los festivos los gestiona ahora el administrador de la app.», también en el GET), y **SUPER y ADMIN** desde el panel web
  (Administración Deportiva → Festivos, `/admin/festivos`). Se guarda quién lo creó: `CREADO_POR_USUARIO_APP_ID` (app) o
  `CREADO_POR_PANEL` (el usuario web).
- Los coordinadores, entrenadores, jugadores y familias **solo ven** los festivos de su equipo en el calendario. Los coordinadores siguen gestionando los horarios (y ven el aviso «cae en festivo»); `/api/app/categorias-edad` sigue abierto a la coordinación. El permiso se comprueba con `EquipoGestionDao.esAdminApp` (nuevo; `esCoordinadorOAdmin` no cambia).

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

## API de la app (solo `esAdminApp`; el resto, 403)

| Método y ruta | Qué hace |
| --- | --- |
| `GET /api/app/periodos-festivos?temporadaId=&incluirSoloTema=` | Lista de la temporada (por defecto, la activa), por fecha. `incluirSoloTema` lo manda la app 1.0.19: se acepta y se ignora. |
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

## Temas de la app

Los temas de la pantalla de arranque **ya no son de los festivos**: tienen su propia tabla y pantalla (`docs/temas-app.md`). `PERIODOS_FESTIVOS` ya no tiene `TEMA_ARRANQUE` ni `SOLO_TEMA` y el código no las lee ni las escribe.

Compatibilidad con la app 1.0.19 (que aún manda y lee esos campos):

- las respuestas siguen llevando `temaArranque: null` y `soloTema: false`;
- `incluirSoloTema` en el GET se acepta y se ignora;
- si un POST/PUT trae `soloTema: true` o un `temaArranque` con valor, la respuesta es **400** («Los temas se gestionan ahora en Administración → Temas. Actualiza la app.»): no se ignora en silencio. Con los dos vacíos o falsos funciona como siempre.
