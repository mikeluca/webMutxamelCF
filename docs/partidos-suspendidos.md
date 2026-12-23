# Partidos suspendidos

Un partido suspendido NO es un partido cancelado ni con el rival retirado: sigue en el calendario y vuelve a jugarse en otra fecha. Columnas en `PARTIDOS` (SQL `2026-12-26_partidos_suspendidos.sql`): `SUSPENDIDO`, `MOTIVO_SUSPENSION` (max. 200), `FECHA_SUSPENSION`.

## Endpoints (app, permiso `puedeGestionarEquipo`)

- `POST /api/app/partidos/{id}/suspender` con `{ "motivo": "...", "avisar": false }` (los dos opcionales). Devuelve `PartidoDTO`.
- `DELETE /api/app/partidos/{id}/suspender`. Devuelve `PartidoDTO`.
- Panel: `POST /admin/calendario-resultados/{id}/suspender` (`motivo`, `avisar`) y `POST .../{id}/quitar-suspension`.

400 si el partido esta cancelado, el rival se ha retirado, tiene resultado ("Este partido ya tiene resultado. Borralo antes de marcarlo como suspendido.") o su directo ya esta en FINAL. Un directo empezado y sin terminar se puede suspender: `GOLES_FAVOR`, `GOLES_CONTRA` y `RESULTADO` quedan a NULL y los eventos se conservan.

## Vuelve a ser normal (un solo sitio: `SuspensionPartidoService.reactivarSiProcede`)

- Cambia el DIA del partido (app, panel o archivo FFCV). Cambiar solo hora, campo o rival no reactiva.
- Se le pone resultado: formulario del partido, panel, acta FFCV y `PUT /api/app/partidos/{id}/estadisticas` (`PartidoEstadisticaServiceImpl` llama a `reactivarSiProcede(..., tieneResultado = true)` justo despues de `partidoDao.actualizar`, en la misma transaccion, antes del `return` de los equipos F8/F5 y antes de guardar las estadisticas de los jugadores). El directo (`PartidoEnVivoServiceImpl`) no puede escribir resultado en un suspendido: rechaza iniciar el directo y anadir eventos.
- Alguien quita la suspension a mano.

Con el cambio de dia, los eventos de un directo a medias pasan a `ANULADO=1`, se recalculan las estadisticas y `AVISO_RESULTADO_ENVIADO` vuelve a 0.

Con el **resultado** sin cambio de dia: si hay un directo empezado sin `FINAL` (por ejemplo suspendido en el minuto 60), sus eventos tambien pasan a `ANULADO=1` (no se borran) y se vacia la cache de estadisticas publicas; asi la ficha y la portada no calculan el partido como en juego y sale `FINALIZADO` con el marcador puesto. No se tocan `AVISO_RESULTADO_ENVIADO` ni las estadisticas de los jugadores (el partido ya esta jugado). Con un directo ya en `FINAL` o sin directo, no se anula nada.

Al quitar la suspension **a mano** (sin resultado ni cambio de dia) el directo se conserva para poder seguirlo.

## Que deja de contar mientras esta suspendido

Pendiente de resultado (Pendientes, Fin de semana, recordatorios), convocatoria nueva o pendiente (la existente se conserva), "Tu proximo partido", portada y carteles del Primer Equipo, estadisticas y resumenes de temporada, `validarPartidoAnteriorTieneResultado`, iniciar directo y justificar ausencias.

Sigue visible en Partidos, calendario, Mis partidos, ficha, panel y web publica (con "Suspendido" y el motivo), en las imagenes de redes (texto "SUSPENDIDO") y en Fin de semana (seccion `suspendidos`). Cuenta como partido de la temporada.

## Compatibilidad

`PartidoDTO`, `ResultadoDTO`, la cabecera de la ficha, Fin de semana y partidos publicos llevan `suspendido` y `motivoSuspension`. La ficha NO tiene un estado nuevo: un suspendido sale como `PROXIMO`, sin marcador, con `suspendido: true`. Las apps 1.0.18 y 1.0.19 pueden seguir editando el partido y poner el resultado.

## Importacion FFCV

Los suspendidos de la temporada activa, aunque su fecha este fuera del rango del archivo, se emparejan con la fila nueva del mismo equipo, jornada, rival (normalizado) y tipo de competicion; el cambio dice "Deja de estar suspendido". Un suspendido que sigue llegando con su fecha antigua no se toca ni se avisa; uno que no viene en el archivo no sale como desaparecido. Un acta de un partido suspendido no es un error: avisa y ofrece `puedeMarcarSuspendido` en la previsualizacion.

## Aviso

Solo con `avisar=true` y solo al marcar. Lo firma el club y llega a jugadores, familias y cuerpo tecnico del equipo (menos quien lo marca) y a jugadores de otros equipos con invitacion aceptada, sin duplicados, en el idioma de cada usuario y despues del commit.
