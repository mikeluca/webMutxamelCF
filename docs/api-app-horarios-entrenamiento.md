# Horario semanal y sesiones de entrenamiento: permisos

## Horario semanal (`/api/app/horarios-entrenamiento`)

| Ruta | Quién |
| --- | --- |
| `GET ?equipoId=` | Quien gestiona el equipo (`puedeGestionarEquipo`: cuerpo técnico del equipo, coordinador, ADMIN_APP). Los entrenadores lo ven en **solo lectura**. |
| `POST`, `PUT /{id}`, `DELETE /{id}` | **Solo coordinadores y ADMIN_APP** (`esCoordinadorOAdmin`). Un entrenador recibe **403**: *«El horario semanal lo gestionan los coordinadores. Puedes cancelar un entrenamiento o crear uno suelto.»* |

La comprobación va **antes** que cualquier otra (un entrenador recibe el 403 aunque el horario no exista).

**La app trabaja siempre con los horarios publicados**, directamente: lo que se cambia en Panel → Horarios queda en un borrador (`HORARIOS_BORRADOR`) que no llega aquí (ni entrenamientos, ni calendario, ni avisos) hasta pulsar «Cargar en la app» (ver [horarios-panel.md](horarios-panel.md)). El borrador no se expone en la API.

## Franja del horario semanal (15:00–23:00)

`POST`/`PUT` del horario semanal: la hora de inicio entre las **15:00 y las 22:59** y la de fin, si la hay, como muy tarde a las **23:00**; si no, **400** *«Los entrenamientos del horario semanal son entre las 15:00 y las 23:00.»*
**No** afecta a las sesiones (`/api/app/sesiones-entrenamiento`): una sesión suelta o la edición de una sesión pueden ir a cualquier hora. Un `PUT` sin `horaFin` cuya hora de fin conservada queda fuera de la franja la borra.
Los horarios antiguos fuera de la franja se siguen listando; solo dan error si se editan sin dejarlos dentro.

## Hora de fin (`horaFin`)

`horaFin` ("HH:mm", opcional) viaja en horarios, sesiones y calendario. Se valida con la hora de inicio: tiene que ser **posterior** y el
entrenamiento no puede durar **más de 3 horas**; si no, **400** con un mensaje claro.

**Compatibilidad** (las apps 1.0.17 y 1.0.18 no la envían): en un `PUT` de horario o de sesión, si `horaFin` **no aparece** en el JSON se
conserva la que tenía; solo se borra con un `null` explícito. Si la que se conserva deja de ser válida porque cambia la hora, se borra.
Las sesiones generadas copian `HORA_FIN` del horario; una sesión suelta (`POST`) y el `PUT` de sesión aceptan `horaFin` con las mismas reglas.

## Cuadrante del club: `GET /api/app/horarios-entrenamiento/club?temporadaId=`

Solo **coordinadores y ADMIN_APP** (403 al resto). Sin `temporadaId`, la temporada activa. Devuelve:

- `horarios`: todos los de la temporada, activos e inactivos: `id`, `equipoId`, `equipoNombre`, `categoria`, `ordenEquipo`, `diaSemana`,
  `hora`, `horaFin`, `lugar`, `activo`.
- `equiposSinHorario`: equipos activos de la temporada sin ningún horario activo (`id`, `nombre`, `categoria`), en el orden del club.
- `lugares`: los lugares distintos usados en la temporada.

## Qué pasa con las sesiones al cambiar un horario

Todo en la misma transacción que el cambio del horario, solo sobre sesiones **PROGRAMADA de hoy en adelante** (las de hoy, si su hora aún no ha llegado):

- Cambia el **día**, o el horario se **desactiva o borra**: las que no tienen actividad se **borran**; las que sí (falta justificada, lista
  revisada o con aviso enviado, asistencia distinta de PRESENTE) se **cancelan** con el motivo «Cambio de horario». Es la misma lógica que los festivos.
- Cambia la **hora, la hora de fin o el lugar** con el mismo día: se actualizan las que nadie ha editado a mano (las que aún tienen la hora,
  la hora de fin y el lugar que tenía el horario antes del cambio).
- Después se rellena la ventana de 2 meses respetando los festivos.

El borrado de un horario es lógico (`ACTIVO = 0`).

## Aviso al equipo

Cada cambio (alta, edición, desactivación, borrado; desde la app o el panel) hace un `MERGE` en `HORARIO_AVISOS_PENDIENTES`. Un scheduler cada 5 minutos
toma los equipos cuyo último cambio tiene más de 10 minutos, envía **un** aviso firmado por el club con el horario completo y borra el registro
(también si el envío falla, y sin avisar si el equipo no tiene jugadores activos). Destinatarios: jugadores y familias del equipo y su cuerpo
técnico, menos quien hizo el cambio si es del cuerpo técnico. Textos en `avisos_es/ca/en.properties` (`horario.*`).

## Sesiones (`/api/app/sesiones-entrenamiento`)

Siguen como antes para el entrenador del equipo (`puedeGestionarEquipo`): crear una sesión **suelta** (sin horario), cancelarla con motivo y
cambiar la hora o el lugar de una sesión concreta (`PUT /{id}`). Nada de eso cambia el horario.

- `POST` devuelve además `enFestivo: "<nombre del festivo>"` si la fecha cae en un periodo festivo del equipo (ver
  [periodos-festivos.md](periodos-festivos.md)); la sesión se crea igualmente.

## Qué sabe la app para pintar la gestión

`GET /api/app/calendario?equipoId=…` devuelve `puedeGestionarHorario` (`true` solo para coordinador y ADMIN_APP): con `false` la app
enseña el horario sin botones de añadir, editar ni borrar. También devuelve `festivos` del equipo en el rango.

El aviso se borra con `DELETE ... WHERE FECHA_ULTIMO_CAMBIO <= limite`: un cambio que llega mientras se envía el aviso deja el registro y sale otro aviso 10 minutos después.
`PUT` y `DELETE` de un horario de otra temporada que no es la activa dan 400 («Solo se puede cambiar el horario de la temporada activa.»).

## Lugar predefinido y observaciones

- **Lugares**: `GET /api/app/lugares-entrenamiento` (con sesión, 401 si no) devuelve `{"predefinidos": [...]}` con, en este orden,
  `Polideportivo Mutxamel "Els Oms" Fútbol`, `Polideportivo Mutxamel "Els Oms" Fútbol Sala` y `Hogar Provincial de Alicante`
  (constante `LugaresEntrenamiento.PREDEFINIDOS`). El lugar sigue siendo texto libre (máx. 150, 400 si pasa): se recorta y, si coincide con una
  opción sin distinguir mayúsculas, tildes, comillas ni espacios, se guarda con el texto exacto de la opción. «Otro…» es texto libre.
- **Observaciones** (`OBSERVACIONES VARCHAR2(500 CHAR)`, SQL `2026-12-22_entrenamientos_observaciones.sql`) en horario semanal y en cada sesión
  (también sueltas). Opcionales, recortadas, vacías = `NULL`, más de 500 → 400. En los PUT, campo ausente = se conserva; `null` explícito = se borra
  (igual que `horaFin`).
- Al generar sesiones se copian las del horario. Al cambiar las del horario se actualizan las sesiones futuras PROGRAMADA cuyas observaciones eran
  las antiguas del horario (las escritas a mano en una sesión se respetan). Cambiar solo las observaciones **no** marca aviso de cambio de horario y el
  aviso no las incluye. El cierre de temporada y el borrador (comparación «Modificado», copia y carga) las tratan como un campo más.
- **Privacidad**: solo las ve quien gestiona el equipo (`puedeGestionarEquipo`: cuerpo técnico, coordinación, ADMIN_APP). Para jugadores y familias
  (calendario del jugador, sesiones, horarios, cuadrante) la API devuelve `null`; nunca salen en Inicio, Pendientes, avisos, emails ni en la web pública.
  Un entrenador de otro equipo que es familia no las ve en el equipo de su hijo.

## Zona del campo (`zona`)

`HORARIOS_ENTRENAMIENTO.ZONA` y `HORARIOS_BORRADOR.ZONA` (SQL `2026-12-23_horarios_zona.sql`): `CAMPO_ENTERO`, `MITAD_1` o `MITAD_2`.
- Solo existe con el lugar `Polideportivo Mutxamel "Els Oms" Fútbol` (`LugaresEntrenamiento.tieneZonas`). Con cualquier otro lugar (o sin lugar) se guarda
  `NULL` aunque llegue una zona. Es opcional, no controla coincidencias entre equipos y **las sesiones no tienen zona** (solo el horario semanal, para pintar).
- Valor que no es uno de los tres → 400. En los PUT, campo ausente = se conserva; `null` explícito = se borra; si el lugar deja de ser Els Oms Fútbol, se borra.
- `zona` va en la respuesta del horario (crear/actualizar/listar), en `GET /club` (cuadrante) y en el borrador.
- `GET /api/app/lugares-entrenamiento` devuelve además `"conZonas": [<lugares con zonas>]` y
  `"zonas": [{"codigo":"CAMPO_ENTERO","nombre":"Campo entero"},{"codigo":"MITAD_1","nombre":"Mitad 1"},{"codigo":"MITAD_2","nombre":"Mitad 2"}]`.
- Cambiar solo la zona **no** marca aviso de cambio de horario ni toca las sesiones. El cierre de temporada la copia con el horario. En el borrador es un campo
  más de la comparación (un cambio solo de zona es «Modificado») y se carga igual.
