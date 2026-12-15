# Guía de importaciones de datos externos

Todas se hacen **subiendo un fichero**, en dos pasos (vista previa y confirmar), desde el panel web (SUPER y ADMIN) o desde
la app (solo `ADMIN_APP`). El servidor nunca descarga nada por su cuenta. Detalle de las rutas de la app en
[api-app-admin-ffcv.md](api-app-admin-ffcv.md).

| Qué | Fichero | De dónde se saca | Panel web | App |
| --- | --- | --- | --- | --- |
| Partidos de la FFCV | `LstPartidos.csv` | intranet de la FFCV | Calendario/Resultados › Importar partidos FFCV | `/api/app/admin/ffcv/partidos/**` |
| Clasificaciones de la FFCV | `ListadoClasificaciones.xlsx` | intranet de la FFCV | `/admin/ffcv/clasificaciones` | `/api/app/admin/ffcv/clasificaciones/**` |
| Clasificación de veteranos (LVCA) | página `.html` guardada | https://ligaveteranosalicante.es/scoretable/ con **Guardar como… → Página web** | bloque "Clasificación de veteranos (LVCA)" de `/admin/ffcv/clasificaciones` | `/api/app/admin/ffcv/veteranos/**` |
| Acta oficial de un partido (FFCV) | página `.html` guardada | partido en ffcv.es › **Guardar como… → «Página web, solo HTML»** | Calendario/Resultados › Importar acta FFCV | — (por ahora) |

## Clasificación de veteranos (LVCA)

- La página guardada solo trae la competición activa al guardar: **guárdala con la pestaña Liga activa y, si quieres la Copa, guárdala otra vez con la pestaña Copa activa e impórtala aparte**.
- Dos formatos (el parser detecta cuál): el nuevo (`div.lvca-app`, `table.lvca-standings`; columnas por el texto de la cabecera) y el antiguo (`/scoretable/`, pestañas y `table.scoretable-tbl`).
- Nombres: la Liga se guarda como "Liga Veteranos Ciudad de Alicante" y la Copa como "Copa grupo C" (el `<h2>` del grupo es solo "Grupo C"; el parser antepone "Copa " para sustituir la ya guardada y no crear otra). Esa regla está en `ClasificacionLvcaParser.nombreCompeticion`.
- Solo se importan las tablas en las que aparece el Mutxamel (la Liga y el grupo de la Copa donde juega); van al equipo `Veteranos`,
  una clasificación por competición. Al confirmar se sustituye solo la competición importada.
- Jornada: la que dice la web ("Tras la jornada 8"); si no la da (formato antiguo, o "Aún sin partidos" en la Copa) se guarda el máximo de PJ de la tabla (0 = sin partidos todavía).
- Los rivales sin club en "Escudos de rivales" se crean sin escudo; hay que subirlo después. Los que ya existen (por nombre
  o alias) se reutilizan.
- Si el equipo `Veteranos` no existe, la importación da un error claro: créalo antes en Equipos.
- No hace falta SQL: un equipo ya podía tener varias clasificaciones (la tabla no restringe por equipo).
- La clasificación pública del equipo trae todas sus competiciones (`competiciones`); la principal sigue en los campos de
  siempre.

## Acta oficial de la FFCV de un partido del Primer Equipo

Deja el partido con los datos **oficiales**: resultado, alineación, goles, cambios, tarjetas y estadísticas. Pasa por una
vista previa y, al confirmar, lo guarda todo en una sola transacción. SQL: `sql/2026-12-15_acta_ffcv.sql`
(`JUGADORES.CODIGO_FFCV`, `PARTIDOS.CODACTA_FFCV` y `FECHA_ACTA_FFCV`, `PARTIDO_LIVE_EVENTOS.USUARIO_APP_ID` admite NULL y
`PARTIDO_LIVE_EVENTOS.ORIGEN` = `DIRECTO` | `ACTA_FFCV`).

### Cómo guardar la página

1. Abre el partido en ffcv.es (la ficha "partido.php?cod_partido=…").
2. **Guardar como…** → tipo **«Página web, solo HTML»**.
3. En el panel: Calendario/Resultados › **Importar acta FFCV** › sube ese `.html`.

El servidor **nunca** descarga nada de ffcv.es: solo procesa el archivo que subes (y no lo guarda). La página lleva todo
el acta en un JSON (`window.__FFCV_BOOTSTRAP_JSON`); el HTML visible no se usa y las fotos no se leen ni se guardan.

### Qué partido y qué equipo

- Solo equipos de la propiedad `actas.ffcv.equipos` (por defecto `Primer Equipo`).
- Nuestro lado: el equipo local o visitante cuyo nombre (normalizado como los clubes) empieza por `MUTXAMEL`; si no,
  «Este acta no es de un partido del Mutxamel».
- El partido se busca en la temporada activa por **fecha** del acta y, si hay varios ese día, por **jornada**. Si no se
  encuentra, la vista previa ofrece los partidos de ±7 días para elegir uno.
- Error si el partido está cancelado, tiene el rival retirado, ya tiene **otro** acta o el acta ya está en otro partido.
- Acta sin cerrar: aviso («los datos pueden cambiar»), se puede importar. Partido suspendido: error.

### Qué se importa

- **Resultado** (`GOLES_FAVOR`, `GOLES_CONTRA`, `RESULTADO`, `CODACTA_FFCV`, `FECHA_ACTA_FFCV`) desde nuestro lado. No toca
  `AVISO_RESULTADO_ENVIADO` ni se envía ningún aviso o push.
- **Alineación**: `PARTIDO_ALINEACION` se sustituye por titulares y suplentes del acta (orden por dorsal). La convocatoria
  no se toca.
- **Eventos** (`ORIGEN = 'ACTA_FFCV'`, `USUARIO_APP_ID` NULL): goles (a favor con jugador; del rival como `GOL_CONTRA` con
  `DORSAL_RIVAL`), cambios del Mutxamel, amarillas, segundas amarillas (como `TARJETA_AMARILLA`: `TarjetasEventos` ya las
  cuenta como expulsión) y rojas directas, de los dos equipos (las del rival con `RIVAL = 1` y dorsal). `MINUTO` es el del
  acta (45+3 → 45). `FECHA` = hora del partido + minuto (+1 s por evento del mismo minuto).
- **Estadísticas**: `PARTIDO_ESTADISTICAS_JUGADOR` se recalcula con la misma lógica del directo (`EstadisticasDeEventos`),
  a partir de los eventos no anulados, y se vacía la caché de estadísticas públicas.
- **Códigos de la FFCV**: se guarda `CODIGO_FFCV` en los jugadores emparejados.

### Qué se anula y qué se conserva

- Los eventos `GOL_FAVOR`, `GOL_CONTRA`, `CAMBIO`, `TARJETA_AMARILLA` y `TARJETA_ROJA` no anulados del partido
  (del directo o de un acta anterior) quedan `ANULADO = 1` con `FECHA_ANULACION`: no se borran.
- `INICIO`, `DESCANSO`, `SEGUNDA_PARTE` y `FINAL` se conservan. Si faltan, se crean con origen `ACTA_FFCV` para que el
  partido quede como un directo terminado.
- **Reimportar** el mismo acta en el mismo partido sustituye lo anterior (sin duplicar).

### Emparejar jugadores

Para cada jugador del acta de nuestro equipo: 1) por `CODIGO_FFCV`; 2) si no, por nombre normalizado (sin tildes ni
mayúsculas, «APELLIDOS, NOMBRE») entre los jugadores activos del equipo y los que se pueden invitar; si coincide también
el dorsal, queda como seguro; 3) si no, sin emparejar. En la vista previa se corrige con un desplegable o se marca «No está
en la base de datos». No se confirma con jugadores sin decidir. Si un código ya lo tiene otro jugador, error.

Un jugador que no está en la base de datos: su gol cuenta en el marcador (con su nombre), pero sus tarjetas, cambios y
alineación no se pueden guardar (la vista previa lo avisa).

### Qué NO se guarda

Árbitros, delegados, técnicos (sus tarjetas se descartan: solo cuentan las de `jugadores_equipo_*`), motivos de las
tarjetas, observaciones, fotos ni los cambios del rival.

### Penaltis

Los goles de penalti (tipo 101 del acta), los nuestros (`GOL_FAVOR`) y los del rival (`GOL_CONTRA`), se guardan con
`PARTIDO_LIVE_EVENTOS.PENALTI = 1` (`sql/2026-12-17_eventos_penalti.sql`); el resto de goles, y los eventos del directo,
quedan con 0. `AUTOR_TEXTO` no cambia: el nombre del goleador si no está en la base de datos (con jugador, nulo) y nada en
el gol del rival. La ficha del partido lo devuelve en cada evento como `penalti` (boolean, `false` en lo que no es gol) y
la app lo muestra como "(p)" en el Detalle y como una "P" en la barra de momentos.

**Para que salgan los penaltis de partidos importados antes, vuelve a importar su acta.** La importación anula los
eventos del acta anterior y crea los nuevos, ya con el penalti. Los goles del directo no se marcan (el retransmisor
de momento no lo permite).

Un tipo de gol que no sea 100 (gol) ni 101 (penalti) se avisa como «tipo de gol desconocido» y se guarda como gol normal.
