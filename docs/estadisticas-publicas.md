# Estadísticas públicas de la temporada

Estadísticas por equipo y por jugador, sin sesión, calculadas con lo que ya hay en la base de datos (sin tablas ni
scripts SQL nuevos).

## Qué equipos

Propiedad `estadisticas.publicas.equipos` (nombres de `EQUIPO` separados por comas; por defecto `Primer Equipo`). En
`application.properties` va sin tildes literales (usar `\uXXXX`). Solo se publican los equipos que además admiten
estadísticas de jugador (F11, `EquipoGestionDao.equipoAdmiteEstadisticas`). Motivo: en la cantera hay menores y sus
estadísticas no se publican. Para añadir el Filial basta con ponerlo en la propiedad: `Primer Equipo,Filial`.

## Qué partidos cuentan

Del equipo, en la temporada activa, **no cancelados**, **sin rival retirado** (`RivalRetirado`), **con resultado**
(`GOLES_FAVOR` y `GOLES_CONTRA` informados) y de `PARTIDOS.TIPO` **LIGA o COPA** (los AMISTOSO y TORNEO no cuentan).

## Cálculo (EstadisticasPublicasServiceImpl)

Una consulta por bloque para todos los partidos del equipo (partidos, alineaciones, eventos de directo, estadísticas y
jugadores); nunca una por partido ni por jugador.

- **Duración** del partido: `2 × retransmision.minutos-parte.<modalidad>` (F11 = 2 × 45 = 90). Un minuto mayor que la
  duración (el añadido) cuenta como la duración.
- **Convocado**: está en `PARTIDO_ALINEACION` (titular o suplente). La tabla del equipo solo lista jugadores que han
  estado en alguna alineación de los partidos que cuentan.
- **Minuto de entrada**: 0 si es titular; si es suplente, el `MINUTO` del `CAMBIO` no anulado en que es
  `JUGADOR_ENTRA_ID`; si no entra, no jugó.
- **Jugó**: titular o ha entrado (aunque entre en el último minuto y le salgan 0 minutos).
- **Minuto de salida**: el menor entre la duración, el `CAMBIO` en que es `JUGADOR_ID`, su `TARJETA_ROJA` y su segunda
  `TARJETA_AMARILLA` (la doble amarilla de `TarjetasEventos.dobles`, con los eventos ordenados por `FECHA, ID`).
- **Minutos** = `max(0, salida − min(entrada, duración))`.
- Solo eventos con `ANULADO = 0` y `RIVAL = 0`.
- **Goles, amarillas y rojas**: de `PARTIDO_ESTADISTICAS_JUGADOR` (la fuente de las estadísticas privadas; ahí la doble
  amarilla ya es 1 roja y 0 amarillas). Las asistencias no salen en lo público.
- **Invitados**: los jugadores de otro equipo (`JUGADORES.EQUIPO_ID` distinto) que están en la alineación cuentan en el
  equipo con el que jugaron y llevan `invitado = true`.

### Minutos desconocidos

Si un partido no tiene eventos de directo, o alguno de los eventos que se necesitan (`CAMBIO`, `TARJETA_ROJA`, segunda
amarilla) tiene `MINUTO` NULL (hay eventos antiguos sin minuto), no se pueden calcular minutos: sus jugadores cuentan
como convocados y titulares/suplentes, pero sin minutos y con `jugo` desconocido (`null`). El DTO lo indica:
`minutosCompletos = false` en el equipo (y entonces `lideres.minutos` va vacío; los `minutos` de la tabla son solo los de
los partidos con minutos conocidos) y `minutosConocidos = false` en ese partido del jugador (`jugo`, `minutoEntrada`,
`minutoSalida` y `minutos` a `null`), para que la app no muestre cifras falsas.

## Menores

`menor = true` si es menor de edad hoy: `ANIO_NACIMIENTO > año actual − 18`. Sin año de nacimiento se aplica la regla de
`FOTO_PUBLICA` de la ficha pública del partido: es mayor si es del propio equipo; si no, se trata como menor.
Un menor sale en la tabla del equipo (con su nombre, como ya sale en la ficha pública del partido y con las mismas
reglas de nombre de retransmisión) pero **sin foto y sin ficha individual** (404). La foto solo se publica de mayores
de edad. El nombre es el de retransmisión si lo tiene; si no, nombre y apellidos.

## Endpoints (`/api/public`, sin sesión)

Los tres llevan `Cache-Control: public, max-age=300`. 404 si el equipo o el jugador no tiene estadísticas públicas.

- `GET /api/public/estadisticas/equipos` → `[{equipoId, nombre}]`.
- `GET /api/public/equipos/{id}/estadisticas-temporada` →
  - `resumen {jugados, ganados, empatados, perdidos, golesFavor, golesContra, posicion, puntos}`: `posicion` y `puntos` de
    `CLASIFICACIONES` (nuestra fila en la competición de liga de la temporada activa: se descartan las competiciones cuyo
    nombre empieza por "Copa" y se toma la de más equipos); `null` si no hay.
  - `racha [{partidoId, jornada, rival, resultado ("GF-GC"), golesFavor, golesContra, esLocal, letra G/E/P, tipo}]`, por
    fecha, con todos los partidos que cuentan.
  - `lideres {goles, minutos, tarjetas}`: top 5 con al menos 1 en ese dato (`minutos` vacío si `minutosCompletos` es
    false; `tarjetas` ordenado por rojas y luego amarillas). Cada elemento tiene la forma de una fila de `jugadores`.
  - `jugadores [{jugadorId, nombre, dorsal, posicion, fotoBase64, menor, invitado, convocatorias, titular, suplente,
    jugados, minutos, goles, amarillas, rojas}]`, por dorsal.
  - `minutosCompletos`.
- `GET /api/public/jugadores/{id}/estadisticas-temporada` → `jugador` (cabecera con equipo, dorsal, posición, foto,
  `nombre` —el de retransmisión si lo tiene, como en la tabla y los líderes— y `nombreCompleto` —nombre y apellidos de
  JUGADORES con los espacios normalizados, siempre, aunque tenga nombre de retransmisión—),
  `totales` y `porPartido [{partidoId, jornada, fecha, rival, esLocal, resultado, convocado, titular, jugo,
  minutosConocidos, minutoEntrada, minutoSalida, minutos, goles, amarillas, roja}]` con todos los partidos que cuentan
  (también aquellos en los que no fue convocado). 404 si nunca ha estado en la alineación de un equipo con estadísticas
  públicas y si es menor de edad.

## Caché

El cálculo de cada equipo se guarda en memoria **5 minutos** (por tiempo). No se invalida al guardar un resultado, una
alineación o un evento de directo: los cambios se ven como mucho a los 5 minutos (más el `Cache-Control` público de otros
5 en navegadores y CDN).

## Valores reales para comprobar tras desplegar

No se puede comprobar en los tests (no hay acceso a PRO). Tras desplegar, en el Primer Equipo deberían salir:

| Jugador | Esperado |
|---|---|
| Aguiar | 1080 minutos |
| Fernández Rodríguez | 1042 minutos |
| Javato | 1038 minutos |
| Juan Carbonell | 987 minutos y 9 goles |
| Tobar | 110 minutos |

Si no coinciden, mirar primero `minutosCompletos` y los partidos con `minutosConocidos = false` (eventos sin minuto), y si
algún partido tiene la alineación sin guardar.
