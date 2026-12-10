# Horario semanal y sesiones de entrenamiento: permisos

## Horario semanal (`/api/app/horarios-entrenamiento`)

| Ruta | Quién |
| --- | --- |
| `GET ?equipoId=` | Quien gestiona el equipo (`puedeGestionarEquipo`: cuerpo técnico del equipo, coordinador, ADMIN_APP). Los entrenadores lo ven en **solo lectura**. |
| `POST`, `PUT /{id}`, `DELETE /{id}` | **Solo coordinadores y ADMIN_APP** (`esCoordinadorOAdmin`). Un entrenador recibe **403**: *«El horario semanal lo gestionan los coordinadores. Puedes cancelar un entrenamiento o crear uno suelto.»* |

La comprobación va **antes** que cualquier otra (un entrenador recibe el 403 aunque el horario no exista).

## Sesiones (`/api/app/sesiones-entrenamiento`)

Siguen como antes para el entrenador del equipo (`puedeGestionarEquipo`): crear una sesión **suelta** (sin horario), cancelarla con motivo y
cambiar la hora o el lugar de una sesión concreta (`PUT /{id}`). Nada de eso cambia el horario.

- `POST` devuelve además `enFestivo: "<nombre del festivo>"` si la fecha cae en un periodo festivo del equipo (ver
  [periodos-festivos.md](periodos-festivos.md)); la sesión se crea igualmente.

## Qué sabe la app para pintar la gestión

`GET /api/app/calendario?equipoId=…` devuelve `puedeGestionarHorario` (`true` solo para coordinador y ADMIN_APP): con `false` la app
enseña el horario sin botones de añadir, editar ni borrar. También devuelve `festivos` del equipo en el rango.
