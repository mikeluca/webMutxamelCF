# El fin de semana del club: de viernes a lunes

Hay partidos que se juegan el viernes o el lunes, así que el "fin de semana" del club va de **viernes a lunes** y se identifica por su viernes. La definición
vive en un solo sitio, `FinDeSemana` (`serviceimpl`); ninguna otra clase calcula el fin de semana por su cuenta.

| Método | Qué hace |
| --- | --- |
| `viernes(fecha)` | De viernes a lunes, el fin de semana en curso (su viernes); de martes a jueves, el próximo |
| `lunes(viernes)` | `viernes + 3` |
| `contiene(viernes, fecha)` | La fecha cae entre el viernes y el lunes, ambos incluidos |
| `terminado(viernes, hoy)` | `hoy` es posterior a su lunes |

Dónde se usa:

- **Panel Fin de semana de coordinación** (`GET /api/app/coordinacion/fin-de-semana`): `desde` y `hasta` son el viernes y el lunes. Partidos, "Sin convocatoria" y
  descansos van de viernes a lunes (un partido del lunes sin convocatoria sale con el botón Recordar; un equipo que juega el lunes no está "Sin partido ni
  descanso"). El lunes enseña el fin de semana en curso; desde el martes, el siguiente. Los resultados pendientes no cambian (últimos 10 días). Un equipo
  cuyo rival se ha retirado sale en Descansan (`docs/partidos-rival-retirado.md`).
- **Imágenes para redes**: previa y resultados cubren de viernes a lunes. Recordatorio de la previa: **jueves 18:00**; de los resultados: **lunes 09:00** (del fin de
  semana en curso). Pendientes de RRSS: previa del jueves 18:00 al lunes; resultados del lunes 09:00 al martes (el lunes se solapan). Ver `docs/api-app-imagenes-redes.md`.
- **Descansos** del próximo partido (`PartidoServiceImpl`): el fin de semana del descanso llega hasta el lunes.
- **Importación FFCV** (`hayImportacionParaFinDeSemana`): de viernes a lunes.

Los nombres de los campos JSON (`desde`, `hasta`) no cambian; solo su valor (`hasta` es ahora el lunes). Tocar un aviso o Pendientes sigue abriendo el fin de semana por su viernes.
