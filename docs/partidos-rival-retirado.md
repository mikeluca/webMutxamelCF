# Partidos con el rival retirado

Si el nombre del rival (`PARTIDOS.RIVAL`, también el de los partidos importados de la FFCV) contiene **"retirado"** o **"retirada"**, sin
distinguir mayúsculas ni tildes ("C.D. Ejemplo (Retirado)", "RETIRADO"), el rival se ha retirado de la competición y **el partido no se va a
jugar**. La regla vive en un solo sitio: `RivalRetirado.es(rival)` (`Partido.isRivalRetirado()`, `PartidoDTO.isRivalRetirado()`, y
`RivalRetirado.sqlNoRetirado(columna)` para las consultas SQL, que es la misma regla).

## Qué deja de pedirse

- **Pendientes** (entrenador y coordinación) y el panel de fin de semana: ni "convocatoria por publicar" ni "resultado por poner".
- **Recordatorios**: el automático de resultado (`RecordatorioResultadoPartidoScheduler`, también filtrado en la consulta SQL) y el manual de
  coordinación (400 con el mensaje) no salen. `CriterioResultadoPartido.estaPendiente` ya no cuenta estos partidos.
- **Inicio** ("Tu próximo partido", `/api/app/inicio/proximos-partidos`): no cuenta como próximo partido ni lleva cuenta atrás; pasa al siguiente.
- **Cartel del Primer Equipo y del Filial**: se salta.
- **Imágenes para redes** de previa y resultados: el partido **sí sale**, con el estado `RIVAL_RETIRADO`: la fila del equipo con el escudo del club rival (el
  del club enlazado) y el nombre sin el "(Retirado)", y el texto gris "RIVAL RETIRADO" en lugar de hora, fecha y campo (previa) o del marcador (resultados).
- **Retransmisión en directo**: no se ofrece en la lista de partidos disponibles.
- **Selector "partidos sin convocatoria"** (`/api/app/partidos/sin-convocatoria`): no lo ofrece (salvo el de una convocatoria ya existente).
- **Crear un partido nuevo**: el partido anterior con el rival retirado no cuenta como "sin resultado" que bloquee el siguiente.

## Qué se bloquea (400: "El rival se ha retirado: este partido no se juega.")

- Crear una convocatoria para ese partido (o cambiar una convocatoria a ese partido).
- Poner el resultado desde la app (`PUT /api/app/partidos/{id}` con resultado).
- Registrar eventos del directo (iniciar el directo, goles…).

Una convocatoria **ya publicada** antes de que el rival se retirara no se borra sola: solo deja de pedirse.

## El nombre del club

La FFCV manda al rival como nombre + "(Retirado)", p. ej. `C.D. Ejemplo "A" (Retirado)`. `PARTIDOS.RIVAL` se guarda tal cual, pero para los clubes
(`NombreClub.normalizar` y `nombreVisible`) la marca **al final** del nombre ("(Retirado)", "(RETIRADA)", "retirado", también tras la letra del equipo, sin
distinguir mayúsculas ni acentos) no forma parte del nombre: se ignora al importar, en "Generar clubes" y en las clasificaciones. Si solo queda la marca
("RETIRADO") no se enlaza ningún club.

"Generar clubes" (Escudos de rivales) vuelve a enlazar los partidos de rival retirado ya importados con el club bueno. Si existe un club sin escudo con
"RETIRADO" en el nombre (creado antes de ignorar la marca), el resumen lo avisa para unirlo a mano con "Unir"; **no se borra nada solo**.

## Importar datos de la FFCV

La vista previa (panel y app) marca la fila con `rivalRetirado: true` ("Rival retirado: no se juega") y los avisos del resultado llevan una línea por partido:
"{equipo}: el {fecha} no juega, el rival ({nombre sin la marca}) se ha retirado." El partido se importa como siempre.

## Panel Fin de semana

Un equipo con un partido de rival retirado ese fin de semana (viernes a lunes) aparece en **Descansan** con `rivalRetirado: true` y `rival` (el nombre sin la marca ni
la letra); los descansos de la FFCV llevan `false` y `null`. No sale en "Sin convocatoria" ni cuenta como "Sin partido ni descanso". Si tiene otro partido
que sí se juega ese fin de semana no está en Descansan. La tarjeta de Pendientes de coordinación no cambia.

## Se sigue viendo

El partido no se oculta del calendario ni de la lista de partidos (tampoco en la web pública). Las respuestas de partidos de la API llevan
`rivalRetirado: true` (`PartidoDTO`, y `cabecera.rivalRetirado` en la ficha pública) para que la app ponga la etiqueta "Rival retirado".
