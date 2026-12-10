# Avisos firmados por el club (comunicaciones sin autor)

Un aviso automático del club (por ahora, el de los [periodos festivos](periodos-festivos.md)) se guarda **sin autor**:
`COMUNICACIONES.USUARIO_AUTOR_ID = NULL` (`sql/2026-12-10_comunicaciones_autor_club.sql`; la clave ajena hacia `USUARIOS_APP` no
cambia: si hay autor, sigue siendo una cuenta válida). Es la única forma de crear una comunicación sin autor:
`ComunicacionService.crearPrivadaDelClub` (y `IdiomasUsuarios.crearPrivadaDelClubPorIdioma`); `crearPrivada` sigue exigiendo un usuario.

## Cómo lo ve la API

En todas las respuestas que devuelven comunicaciones (lista de conversaciones, avisos, mensajes de un chat y detalle
`GET /api/app/comunicaciones/{id}`), un aviso sin autor lleva:

| Campo | Valor |
| --- | --- |
| `autorNombre` | `"Mutxamel CF"` (texto fijo, igual en es, ca y en) |
| `autorRol` | `"CLUB"` |
| `autorId` (en el detalle, `usuarioAutorId`) | `0` |
| `delClub` | `true` (la 1.0.16 ya lee `autorNombre` y usa 0 cuando no hay id, así que lo muestra bien sin actualizarse) |

Una comunicación normal no cambia: su autor, su rol y `delClub: false`.

## Chats privados

Los avisos del club van en **su propio hilo**: contraparte `0` ("Mutxamel CF", rol `CLUB`) en `GET /conversaciones`, y
`GET /api/app/comunicaciones/conversacion/0` (y su `PUT .../leida`) devuelven sus mensajes. Es un hilo de **solo lectura**: no se puede
escribir a "Mutxamel CF" (el id 0 no es un destinatario permitido: 403 al intentarlo).

## Reportes

Un aviso del club **no se puede reportar**: `POST /api/app/comunicaciones/{id}/reportar` responde **400** "Los avisos del club no se pueden reportar".

## Otros usos de `USUARIO_AUTOR_ID` revisados

Lectura del autor (`ComunicacionDaoImpl`: NULL ya no es el usuario 0), `guardar` (tipos JDBC explícitos para insertar NULL), chats
agrupados por interlocutor (`COALESCE(autor, 0)`), conversación con el hilo del club (`autor IS NULL`), contadores de no leídos (por
contraparte 0), reportes (`AUTOR_ID` ya admitía NULL), moderación (guarda también en el servicio) y la limpieza de cuentas (solo mira
`USUARIO_AUTOR_ID = ?`, un NULL no coincide con ninguna cuenta).
