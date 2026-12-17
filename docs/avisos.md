# Avisos automáticos: textos, idiomas y cuándo se envían

Todos los avisos automáticos (bandeja, push y emails a usuarios) salen en el idioma de la cuenta que los recibe:
castellano (`es`), valenciano (`ca`) o inglés (`en`). **Para cambiar un texto solo hay que tocar los `.properties`**;
no hace falta tocar Java.

## Dónde están los textos

| Qué | Fichero |
| --- | --- |
| Bandeja y push | `service/src/main/resources/i18n/avisos_es.properties`, `avisos_ca.properties`, `avisos_en.properties` |
| Emails a usuarios de la app | `mvc/src/main/resources/emails/emails_es.properties`, `emails_ca.properties`, `emails_en.properties` |

Los emails internos del club (pedido de la tienda, contacto, recordatorio de importar de la FFCV, reporte de contenido)
van en castellano y siguen en el código (`ComunicacionesService`; el del reporte de contenido lo arma `AppReporteComunicacionController`). El recordatorio de la FFCV dice dónde subir los datos (panel web o Área Club › Administración › Subir datos FFCV) y el reporte termina con «Revísalo en la app: Área Club › Administración › Moderación».

### Reglas de los ficheros

- UTF-8. Un texto por clave; los tres ficheros tienen **las mismas claves y los mismos marcadores en cada clave**
  (lo comprueba `TextosAvisosTest`: si añades una clave en un idioma y no en los otros, o cambias un marcador, el test
  falla).
- Los marcadores son con nombre, `{jugador}`, `{rival}`..., y **no son `MessageFormat`**: se sustituyen tal cual, así
  que los apóstrofos del valenciano van sin duplicar.
- `\n` es un salto de línea. Los títulos no llevan saltos de línea.
- Lo que escribe la gente (motivos, nombres de equipos, rivales, equipajes, nombres de jugadores, título de una
  noticia) **no se traduce**: entra como valor del marcador.
- Si falta una clave en `ca` o `en`, se usa la de `es` y se deja un `WARN` en el log (`TextosAvisos`).
- Las claves `*.push` son el texto del push cuando es distinto del de la bandeja. Sin clave `.push`, el push lleva el
  mismo texto que la bandeja.
- Si el partido (o la sesión) no tiene hora, se usa la variante sin hora: `recordatorioConvocatoria.textoSinHora`,
  `entrenamientoCancelado.textoSinHora`, `convocatoria.nueva.{jugador,familia}SinHora`,
  `invitacion.convocado.{jugador,familia}SinHora` y `cambio.partidoSinHora`.

### Formatos de los marcadores

| Marcador | Formato |
| --- | --- |
| `{fecha}` (y `{fechaAntigua}`, `{fechaNueva}`) | día de la semana + d/M: `sábado 25/10`, `dissabte 25/10`, `Saturday 25/10` |
| `{fechaCompleta}` | d/M/aaaa: `10/6/2027` |
| `{hora}`, `{horaCitacion}` | HH:mm, sin "h" detrás: `09:30` |
| `{nombres}` | lista con la palabra de `lista.y`: `Ana, Luis y Marta` / `Ana, Luis i Marta` / `Ana, Luis and Marta` |

### El campo `accion` del push de convocatoria

El data de los push de convocatoria (`tipo` = `CONVOCATORIA`) lleva además `accion`, para que la app sepa qué ha pasado
sin leer el texto (que va en el idioma de la cuenta). `tipo` y `pantalla` no cambian.

| `accion` | Cuándo |
| --- | --- |
| `NUEVA` | Convocatoria nueva y "convocado con otro equipo" (`convocatoria.nueva.*`, `invitacion.convocado.*`) |
| `CAMBIO` | Cambia la hora, el lugar, el partido o el equipaje (`convocatoria.cambio.*`) |
| `QUITADO` | Quitan al jugador de la convocatoria, también al pasar a jugar con otro equipo (`convocatoria.quitado.*`, `invitacion.liberado.*`) |
| `ANULADA` | Se borra la convocatoria (`convocatoria.anulada.*`) |

Los avisos de invitados con otro `tipo` (`INVITACION_*`) no llevan `accion`. La fila de la bandeja (`NOTIFICACIONES_APP`)
no guarda el data, así que no lleva `accion`: la app la reconoce por el título como respaldo.

### Cómo se montan los avisos de convocatoria

Nueva, cambio y "convocado con otro equipo":

1. El texto base (`convocatoria.nueva.*`, `convocatoria.cambio.*` o `invitacion.convocado.*`).
2. Si hay equipaje, un párrafo con `equipaje.principal` y, si hay mochila, `equipaje.mochila` en la misma línea.
3. Al final, en párrafo aparte, `ducha`.

En un cambio, `{cambios}` son las piezas `cambio.*` que apliquen separadas por `; `. Si cambia el equipaje, el párrafo del
equipaje nuevo (o `equipaje.ninguno`). El título es `convocatoria.cambioEquipaje.titulo` si solo cambia el equipaje y
`convocatoria.cambio.titulo` en cualquier otro caso.

### El motivo

El motivo que escribe una familia o coordinación va **siempre como párrafo aparte** (clave `motivo`) y **solo en la
bandeja, nunca en el push**. La excepción es el motivo de `entrenamientoCancelado`, que lo escribe el entrenador y va en
la bandeja y en el push (sin espacios ni puntos finales sobrantes; si queda vacío no se añade el párrafo).

### Versión jugador / familia

`.jugador` para la cuenta del propio jugador y `.familia` para las familias. Una cuenta que es a la vez la del
jugador y de familia recibe la del jugador.

## Cuándo se envía cada aviso

"Cuenta" = bandeja + push. Cuando se avisa a varios destinatarios se crea **una comunicación por idioma**.

### Piezas comunes (no son avisos por sí solas)

`motivo`, `ducha`, `equipaje.principal`, `equipaje.mochila`, `equipaje.ninguno`, `lista.y`, `directo.sinGoleadores`,
`directo.golSinAutor`, `directo.golPropiaPuerta`.

### 1. Convocatorias

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `convocatoria.nueva.*` | El entrenador crea la convocatoria, o añade a alguien al editarla | Cada jugador convocado y su familia (no a quien ha justificado su ausencia) | No |
| `convocatoria.cambio.*`, `cambio.*` | Cambia la hora de citación, el lugar, el partido o el equipaje | Convocados que siguen e invitados autorizados que siguen | No |
| `convocatoria.cambioEquipaje.titulo` | Solo cambia el equipaje | Igual que el anterior | No |
| `convocatoria.quitado.*` | Quitan a un jugador de la convocatoria al editarla | El jugador y su familia | No |
| `convocatoria.anulada.*` | Se borra la convocatoria | Jugadores convocados y familias | No |
| `convocatoria.quitadosAusencia.*` | Al cambiar de partido, quitados por tener ausencia justificada en el nuevo | Cuerpo técnico del equipo (menos quien edita) | No |

### 2. Ausencias a partidos (familia o jugador justifica)

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `ausencia.justificada.*` | Justifican una ausencia de un jugador no convocado | Cuerpo técnico (o coordinación si no hay) | Sí: sin el motivo |
| `ausencia.convocado.*` | Justifican una ausencia de un convocado y hay otros disponibles | Ídem | Sí: sin el motivo |
| `ausencia.quitado.*` | Justifican una ausencia de un convocado y no quedan disponibles: se le quita | Ídem | Sí: sin el motivo |
| `ausencia.retirada.*` | Retiran la justificación | Ídem | No (no lleva motivo) |

### 3. Jugadores invitados de otros equipos

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `invitacion.pendiente.*` | Un entrenador invita a un jugador de otro equipo | Coordinación | Sí (`.push`) |
| `invitacion.rechazada.*` | Coordinación rechaza la invitación | Quien invitó | Sí: sin el motivo |
| `invitacion.liberar.*` | El jugador está convocado con su equipo ese día: se pide al entrenador que lo libere | Cuerpo técnico del equipo de origen | Sí (`.push`) |
| `invitacion.plazo.*` | Pasan 12 horas sin liberar | Coordinación | Sí (`.push`) |
| `invitacion.convocado.*` | El invitado queda autorizado | El jugador y su familia | No |
| `invitacion.autorizadaOrigen.*` | El invitado queda autorizado y su equipo no juega ese día | Cuerpo técnico del equipo de origen | No |
| `invitacion.informativa.*` | Queda autorizado, su equipo juega ese día y no lo tenía convocado | Cuerpo técnico del equipo de origen | No |
| `invitacion.liberadaCoordinacion.*` | Coordinación libera al jugador | Cuerpo técnico del equipo de origen | No |
| `invitacion.liberado.*` | Lo quitan de la convocatoria de su equipo porque juega con el otro | El jugador y su familia | No |
| `invitacion.anulada.{quitado,borrada,cancelado,aplazado}.titulo` + `invitacion.anulada.*` | Se anula lo que ya estaba autorizado (lo quitan, se borra la convocatoria, se cancela o aplaza el partido) | El jugador y su familia; el cuerpo técnico del equipo de origen recibe el texto `.familia` | No |
| `invitacion.aplazadas.*` | Cambia la fecha del partido de destino y se anulan las invitaciones | Quien invitó (uno por persona) | Sí (`.push`) |
| `invitacion.enEspera.*` | El equipo de origen mueve un partido a ese día y el invitado vuelve a esperar a su entrenador | El jugador y su familia | No |
| `invitacion.desestimada.*` | La familia desestima a un invitado autorizado | Quien lo convocó | Sí: sin el motivo |

### 4. Entrenamientos

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `falta.*` | Se pasa lista y el jugador figura con falta | El jugador (`.jugador`) y su familia (`.familia`) | No |
| `malComportamiento.*` | Se marca mal comportamiento | Coordinadores | No |
| `entrenamientoCancelado.*` | El entrenador cancela una sesión | Jugadores y familias del equipo | No (el motivo va en los dos) |
| `faltaJustificada.*` | Una familia justifica una falta a un entrenamiento | Entrenadores del equipo | Sí: sin el motivo |
| `justificacionRetirada.*` | Retiran la justificación | Entrenadores del equipo (menos quien la retira) | No (no lleva motivo) |
| `pasarLista.hoy` / `pasarLista.otroDia` | 2 horas después del entrenamiento sin lista revisada | Entrenadores del equipo | No |

### 5. Partidos: recordatorios y tarjetas

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `resultadoPendiente.*` | Job automático: el partido terminó y falta el resultado | Entrenadores del equipo | No |
| `recordatorioConvocatoria.*` | Coordinación pulsa "recordar convocatoria" | Entrenadores del equipo | No |
| `recordatorioResultado.*` | Coordinación pulsa "recordar resultado" | Entrenadores del equipo | No |
| `tarjetas.*` | Al guardar las estadísticas (o al terminar la retransmisión con tarjetas, si el partido no tenía estadísticas) se cruza un umbral de amarillas o hay roja | Entrenadores (o coordinación) | No |

### 6. Partido en directo (todas las cuentas con la preferencia de resultados + topics)

`directo.alineacion.*` (`titulo`, `texto` con suplentes y `textoSinSuplentes` cuando la alineación no los lleva; los nombres son los de
retransmisión del jugador), `directo.inicio.*`, `directo.gol.*` (con o sin minuto), `directo.golContra.*`,
`directo.golAnulado.*`, `directo.descanso.*`, `directo.segundaParte.*`, `directo.final.*`. El marcador
(`Mutxamel C.F. 2 - 1 Rival`) no cambia con el idioma.

**Gol del rival con dorsal.** `POST /{partidoId}/gol-contra` admite `dorsal` (0-99). Con dorsal el aviso usa las claves
`directo.golContra.textoDorsal` (con minuto) y `directo.golContra.textoDorsalSinMinuto`; sin dorsal, las de siempre
(`directo.golContra.texto` y `directo.golContra.textoSinMinuto`):

| Clave | es | ca | en |
|---|---|---|---|
| `directo.golContra.textoDorsal` | `Dorsal {dorsal} · Minuto {minuto}'` + salto doble + `{marcador}` | `Dorsal {dorsal} · Minut {minuto}'` + ... | `Number {dorsal} · Minute {minuto}'` + ... |
| `directo.golContra.textoDorsalSinMinuto` | `Dorsal {dorsal}` + salto doble + `{marcador}` | `Dorsal {dorsal}` + ... | `Number {dorsal}` + ... |

Mismo formato que `directo.golContra.texto` (minuto con `'`, dos saltos de línea `\n\n` antes del marcador). Un gol siempre
lleva minuto en juego (el propuesto por el servidor si la app no lo manda), así que `...SinMinuto` solo existe por
simetría con las claves de siempre.

**Data para abrir la ficha del partido.** Todos estos avisos llevan el partido (textos, destinatarios y preferencias no
cambian):

- A las cuentas: `referenciaId` = id del partido (también en la notificación de la bandeja) y, en el data del push,
  `"tipo": "RESULTADO"`, `"pantalla": "FICHA_PARTIDO"` y `"partidoId"`.
- A los topics `resultados_es/ca/en` y al antiguo `resultados`: el mismo data (`tipo`, `pantalla`, `partidoId`).
- Al topic del partido `partido_{partidoId}_es/ca/en` (ver "Topics de FCM"): el mismo aviso y data que a `resultados_{idioma}`.
- Excepción: el endpoint antiguo de alineación por texto (sin `partidoId`) sigue sin `referenciaId` ni data extra.

**Cambios y tarjetas de la retransmisión no avisan.** El cambio (`POST /{partidoId}/cambio`) y la tarjeta
(`POST /{partidoId}/tarjeta`) no generan ningún push, ni a las cuentas ni a los topics; solo se ven en la ficha pública y
en el estado de la retransmisión. Tampoco avisan corregir su minuto ni deshacerlos. La alineación solo avisa si se envía
con `avisar: true` (reenviarla sin `avisar` no vuelve a avisar). Lo único que avisa por tarjetas es el aviso interno
`tarjetas.*` al cuerpo técnico (sección 5), que se dispara al terminar el partido con las tarjetas de la retransmisión
igual que al guardar las estadísticas. Los textos fijos de la ficha pública (`ficha.amistoso`, `ficha.copa`,
`ficha.liga`, `ficha.jornada`, `ficha.separador.descanso`, `ficha.separador.final`, `ficha.rival` y
`ficha.rival.dorsal`) viven en el mismo catálogo.

**Las tarjetas del rival tampoco avisan.** `POST /{partidoId}/tarjeta` con `"rival": true` no genera push (ni a las
cuentas ni a los topics), no cuenta en las estadísticas ni en el ciclo de sanciones y **no dispara `tarjetas.*`** al
terminar el partido: ese aviso interno solo mira las tarjetas de nuestros jugadores.

### 7. Temporada, continuidad y cuentas

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `continuidad.titulo`, `continuidad.uno` / `.varios` | Se pregunta la continuidad | Cada cuenta con jugadores preguntados (una por cuenta, con todos los nombres) | No |
| `continuidad.recordatorio.titulo`, `continuidad.recordatorio.uno` / `.varios` | Recordatorio semanal | Cuentas que no han contestado | No |
| `continuidad.noSigue.*` | La familia responde que no seguirá | Coordinadores | No |
| `continuidad.duda.*` | La familia responde que duda | Coordinadores | No |
| `temporadaNueva.*` | Se cierra la temporada y empieza la nueva | Todas las cuentas activas con la preferencia | No |
| `cuentaSinJugadores.*` | Job diario: cuenta sin jugadores activos, se avisa de su desactivación | La cuenta (push, bandeja y email) | No |

### 8. Noticias y moderación

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `noticia.titulo` | Se publica una noticia nueva (el cuerpo es el título de la noticia, sin traducir) | Todas las cuentas con la preferencia + topics de noticias | No |
| `reporte.*` | Un usuario reporta un mensaje | Administradores de la app | No |

### 9. Imágenes para redes (recordatorio a Retransmisión)

Las imágenes de la previa y de los resultados **ya no se generan solas**: las genera a mano Retransmisión (o un
administrador de la app) en Directo y RRSS › Imágenes para redes. El `ImagenesRedesScheduler` solo **recuerda** hacerlo,
y generarlas a mano no avisa a nadie. Contrato completo en `docs/api-app-imagenes-redes.md`.

| Clave | Cuándo | A quién | Push distinto |
| --- | --- | --- | --- |
| `imagenesRedes.recordatorioPrevia.titulo` / `.texto` | Jueves 18:00 (Europe/Madrid), si para el fin de semana que empieza al día siguiente (viernes a lunes) **no hay** imágenes de PREVIA generadas | Cuentas activas con rol `RRSS` (ya no `RETRANSMISION`); si no hay ninguna, las de `ADMIN_APP` (bandeja + push, en el idioma de cada cuenta) | No |
| `imagenesRedes.recordatorioResultados.titulo` / `.texto` | Lunes 09:00 (Europe/Madrid), si para el fin de semana en curso (el que acaba ese lunes) **no hay** imágenes de RESULTADOS generadas | Igual | No |

Si ya están generadas no se manda nada. Se respeta la preferencia de comunicaciones de cada cuenta.

**Datos del push** (`data`, todos strings; la bandeja guarda el tipo `IMAGENES_REDES` y `referenciaId` = viernes como `yyyyMMdd`):

| Campo | Valor | Para qué |
| --- | --- | --- |
| `tipo` | `IMAGENES_REDES` | La app abre la sección Imágenes para redes |
| `pantalla` | `IMAGENES_REDES` | Igual (mismo valor que `tipo`) |
| `tipoImagen` | `PREVIA` o `RESULTADOS` | La pestaña que se abre |
| `desde` | `yyyy-MM-dd` (el viernes del fin de semana) | El fin de semana que se abre |

### Solicitudes de acceso de las familias

Contrato completo en `docs/api-app-solicitudes-familia.md`. Los avisos son bandeja + push, uno por cuenta y en su idioma
(no una comunicación). Todos llevan `data.tipo` y `data.pantalla` para que la app abra la pantalla.

| Clave | Cuándo | A quién | `tipo` / `pantalla` | Push distinto |
| --- | --- | --- | --- | --- |
| `solicitudFamilia.nueva.*` | La solicitud queda lista para revisar (email confirmado, o enviada con sesión) | Coordinación, administradores de la app y los entrenadores de los equipos de las coincidencias (no a quien la pide) | `SOLICITUD_FAMILIA` / `SOLICITUDES_FAMILIA` | Sí (`.push`): **sin datos del menor ni de la familia**, "Nueva solicitud de acceso de una familia"; la bandeja tampoco los lleva |
| `solicitudFamilia.aprobada.*` | Se aprueba un hijo | Solo la cuenta que pidió el acceso, no a los familiares ya vinculados con ese jugador. "Ya puedes ver la información de {jugador}" | `SOLICITUD_FAMILIA_RESPUESTA` / `MI_SOLICITUD_FAMILIA` | No |
| `solicitudFamilia.rechazada.*` | Se rechaza un hijo | Igual que el anterior | `SOLICITUD_FAMILIA_RESPUESTA` / `MI_SOLICITUD_FAMILIA` | Sí: el motivo (si lo hay) va solo en la bandeja, como el resto de motivos |
| `solicitudFamilia.recordatorio.*` | Job diario a las 10:00: hay solicitudes `PENDIENTE` de más de 2 días | Coordinación y administradores de la app | `SOLICITUD_FAMILIA` / `SOLICITUDES_FAMILIA` | No |

Emails (un solo idioma, el de la petición o el de la cuenta):

| Plantilla (`emails_*.properties`) | Cuándo | Idioma |
| --- | --- | --- |
| `solicitudFamilia.*` | Se registra una familia, o pide otro código: el código de 6 dígitos para **confirmar el email de la solicitud** (no es una invitación). Caduca en 5 días | El de la petición |
| `solicitudFamiliaAprobada.*` | Se aprueba el **primer** hijo de una solicitud: "Ya tienes acceso a la app", con el/los jugadores aprobados y el bloque `rol.FAMILIAR` | La cuenta |
| `solicitudFamiliaOtroAprobado.*` | Se aprueba otro hijo de la misma solicitud: email corto ("Acceso aprobado a {jugador}") | La cuenta |
| `solicitudFamiliaRechazada.*` | Se rechaza un hijo. `{motivo}` (`solicitudFamiliaRechazada.motivo`) solo si el revisor escribió uno | La cuenta |
| `solicitudFamiliaCaducada.cuerpo.cuentaBorrada` / `.cuentaConservada` | Job diario a las 04:00, **solo** si caducó SIN revisarse (`PENDIENTE_EMAIL` o `PENDIENTE`): el registro creó la cuenta y se ha borrado, o la cuenta ya tenía roles y se conserva (cambia dónde puede volver a pedirlo). Al borrar una `RECHAZADA` no se envía nada | La cuenta |

Los emails de la aprobación y del rechazo salen tras confirmarse la operación y son best-effort: si el envío falla se registra y no se deshace nada. `solicitudFamilia.y` es la palabra que une los nombres ("Pepe García y Ana García").

El código de activación de las **invitaciones** (`invitacion.*`), de los reenvíos y del registro de familias dura **5 días
(120 horas)**: una sola constante, `UsuarioAppService.HORAS_VALIDEZ_ACTIVACION`; el texto de los emails usa el marcador
`{dias}`. El código de recuperación de contraseña sigue en 30 minutos.

## Topics de FCM (gente sin cuenta)

| Topic | Contenido |
| --- | --- |
| `resultados_es`, `resultados_ca`, `resultados_en` | Avisos del directo, cada uno en su idioma |
| `partido_{partidoId}_es`, `partido_{partidoId}_ca`, `partido_{partidoId}_en` | "Seguir este partido": los mismos avisos del directo (mismo título, texto y data) que `resultados_{idioma}`, solo de un partido. Solo los avisos con `partidoId` (no la alineación antigua por texto). La app se suscribe y se da de baja ella sola |
| `noticias_es`, `noticias_ca`, `noticias_en` | `noticia.titulo` + título de la noticia |
| `resultados`, `noticias` (antiguos) | Lo mismo, en castellano, para las versiones de la app que aún no se suscriben por idioma. Marcados con `TODO` en el código (`PartidoEnVivoServiceImpl`, `NoticiaAdminController`) para quitarlos cuando la versión mínima obligue a actualizar |

## Emails a usuarios

Un solo idioma (el de la cuenta), sin separador, salvo la invitación para activar la cuenta (la persona todavía no
tiene la app): castellano, valenciano e inglés con el separador de siempre.

| Plantilla (`emails_*.properties`) | Cuándo | Idioma |
| --- | --- | --- |
| `invitacion.*` | Se crea o se reenvía la invitación de la cuenta | Los tres, con separador |
| `cuentaActivada.*`, `rol.*` | La cuenta se activa. Las secciones `rol.*` (JUGADOR, FAMILIAR, ENTRENADOR, COORDINADOR, RETRANSMISION, RRSS y ADMIN_APP) se añaden según los roles; un ADMIN_APP recibe también la de COORDINADOR | La cuenta (el que manda la app al activar) |
| `codigoRecuperacion.*` | "¿Has olvidado tu contraseña?" | El que manda la app en la petición; si no, el de la cuenta |
| `contrasenaCambiada.*` | Se cambia la contraseña | La cuenta |
| `cuentaSinJugadores.*` | Job diario (ver arriba). Recuerda que se puede pedir acceso a otro jugador desde la app | La cuenta |
| `solicitudFamilia*.*` | Registro de familias (ver arriba) | El de la petición / la cuenta |

## Cómo añadir o cambiar un aviso

1. Cambiar el texto: editar la misma clave en los tres ficheros de `i18n/` (o `emails/`), conservando los marcadores.
2. Aviso nuevo: añadir la clave en los tres ficheros y usarla desde el servicio con `TextosAvisos.texto(idioma, clave, ...)`.
   Para varios destinatarios, `IdiomasUsuarios.crearPrivadaPorIdioma(...)` crea una comunicación por idioma.
3. Ejecutar `mvn test`: `TextosAvisosTest` comprueba que las tres versiones tienen las mismas claves y marcadores.
