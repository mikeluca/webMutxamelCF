# Horarios en el panel (`/admin/horarios`): entrenamientos y partidos en casa

Pantalla de **Administración Deportiva** (menú, junto a Festivos). Acceso: **SUPER y ADMIN** (ver `PermisosPanel`); OFICINA recibe 403.

## El borrador (lo que se hace en el panel no llega a la app)

Todo lo que se cambia en esta pantalla se guarda en un **borrador** (`HORARIOS_BORRADOR`, SQL `2026-12-20_horarios_borrador.sql`) que **no llega a la app**:
ni se crean ni se tocan entrenamientos, ni cambia el calendario, ni se avisa a los equipos. Hasta pulsar **«Cargar en la app»**, lo del panel es solo para probar.
La app (`/api/app/horarios-entrenamiento/**` y Gestión del calendario) trabaja siempre con los horarios publicados, directamente, como antes.

- **Un solo borrador para todo el club**, de la temporada activa, compartido por todos los usuarios del panel. «Hay borrador» = hay filas en `HORARIOS_BORRADOR`
  de la temporada activa.
- **Primer cambio:** con el primer guardar o borrar sin borrador se copian al borrador **todos** los horarios publicados de la temporada activa (activos e
  inactivos), con su `HORARIO_ID` y `BASE_FECHA_ACTUALIZACION` = su `FECHA_ACTUALIZACION`; después se aplica el cambio, todo en una transacción.
- **Guardar** cambia la fila del borrador o crea una nueva (`HORARIO_ID` NULL). Valida lo mismo que el servicio de horarios (día 1–7, hora, hora de fin posterior
  y como mucho 3 h, equipo existente; reutiliza `HorasEntrenamiento`). **Borrar** marca `BORRADO = 1` en una fila publicada («Se quitará»; el modal ofrece
  **Recuperar**) y elimina del todo una fila nueva del borrador.
- **Marcas en el cuadrante** (y columna «Estado» de la tabla imprimible): nuevo (borde verde, «Nuevo»), modificado (borde naranja, «Modificado»; el `title` dice qué hay
  en la app), se quitará (gris y tachado, «Se quitará») y un icono rojo si el horario se cambió en la app mientras tanto. Los equipos sin horario salen del borrador.
- **Banda fija arriba** con «Borrador: N cambios sin cargar en la app (último cambio: usuario, fecha y hora)», **Cargar en la app** (deshabilitado si no hay cambios),
  **Descartar borrador** (con confirmación) y el interruptor «Ver lo que hay en la app», que pinta lo publicado en solo lectura.
- Las demás temporadas siguen en solo lectura y siempre muestran lo publicado.

### Solo cuentan como cambios del borrador las filas tocadas en el panel; lo demás sigue a la app

`HORARIOS_BORRADOR.EDITADO` (SQL `2026-12-21_horarios_borrador_editado.sql`) distingue las filas **tocadas en el panel** (`EDITADO = 1`: guardar, borrar, recuperar y las filas nuevas)
de las que solo se **copiaron** de lo publicado (`EDITADO = 0`).

- Una fila con `EDITADO = 0` es siempre **sin cambios** y nunca es un conflicto, aunque coordinación haya cambiado ese horario en la app después de empezar el borrador.
  El cuadrante la pinta con los **valores publicados actuales** (y de ahí salen también los «Equipos sin horario» y los lugares); si el publicado ya no está en la temporada, no se pinta.
  Al cargar no se toca: lo que coordinación cambió en la app se queda y su equipo no recibe un aviso con el horario antiguo.
- Al **tocar por primera vez** una fila con `EDITADO = 0`, antes de aplicar el cambio se **refresca** con lo publicado ahora (día, hora, fin, lugar, activo y
  `BASE_FECHA_ACTUALIZACION` = su `FECHA_ACTUALIZACION` actual): el punto de partida es lo que la persona veía en el cuadrante.
- El conflicto «cambiado en la app mientras tanto» solo cuenta en filas con `EDITADO = 1`: se editaron en el panel y, después, alguien las cambió en la app.

### Qué cambia el borrador respecto a lo publicado (`HorarioBorradorService.comparar`)

| Tipo | Cuándo |
| --- | --- |
| Nuevo | fila sin `HORARIO_ID` |
| Modificado | fila con `HORARIO_ID` cuyo día, hora, hora de fin, lugar o activo difiere del publicado (se guardan «antes» y «después») |
| Se quitará | fila con `BORRADO = 1` |
| Cambiado en la app mientras tanto | fila con `HORARIO_ID` cuyo horario publicado tiene ahora una `FECHA_ACTUALIZACION` distinta de `BASE_FECHA_ACTUALIZACION` |
| Creado en la app después de empezar el borrador | horario publicado de la temporada que no está en el borrador: **al cargar no se toca**, solo se informa |

### Cargar en la app

- `GET /admin/horarios/cargar`: la vista previa. Totales («Se crearán N horarios, se cambiarán N y se quitarán N, en N equipos. Cada equipo afectado recibirá un
  aviso con su horario nuevo unos 10 minutos después.»), la lista por equipo con «antes → después», en rojo los cambiados en la app mientras tanto (con lo que hay
  ahora y lo que pondrá el borrador, y la casilla obligatoria «Sustituir también los cambiados en la app») y en gris los creados en la app («Se mantienen»).
- `POST /admin/horarios/cargar` (`sustituir`): comprueba que el borrador es de la temporada activa («El borrador es de otra temporada: descártalo.») y, si hay
  cambiados en la app, que se marcó la casilla. **En una sola transacción** usa los métodos de siempre de `HorarioEntrenamientoService` con el usuario del panel
  (así se ajustan los entrenamientos y se marca el aviso, uno por equipo): nuevos → `crear` (y `actualizar` con `activo = false` si la fila está inactiva),
  modificados → `actualizar`, se quitarán → `eliminar`; después vacía el borrador. Si algo falla no se aplica nada y el borrador se queda como estaba.
  Mensaje: «Horarios cargados en la app: N creados, N cambiados, N quitados. Entrenamientos actualizados: N, borrados: N, cancelados: N. Los equipos recibirán el aviso en unos minutos.»
- `POST /admin/horarios/descartar`: vacía el borrador (los horarios de la app no cambian).
- **Cierre de temporada:** borra el borrador de la temporada que acaba (`CierreTemporadaDao.eliminarBorradorHorarios`, en el paso de horarios; queda en el log del cierre).

## Franja del horario semanal: de 15:00 a 23:00

El horario semanal solo admite entrenamientos **de 15:00 a 23:00**: hora de inicio entre las 15:00 y las 22:59 (sin hora de fin, como muy tarde a las 22:59) y hora de fin,
si la hay, como muy tarde a las 23:00. Si no, 400 «Los entrenamientos del horario semanal son entre las 15:00 y las 23:00.» (`HorasEntrenamiento.validarFinSemanal`, con
`INICIO_MINIMO` y `FIN_MAXIMO`). Se aplica en `crear` y `actualizar` de `HorarioEntrenamientoServiceImpl` (app y panel) y al guardar en el borrador. **No** se aplica a las
sesiones sueltas ni a editar una sesión concreta (un entrenamiento extra de sábado por la mañana tiene que poder crearse).

- Un `PUT` sin `horaFin` (apps 1.0.17/1.0.18) cuya hora de fin conservada queda fuera de la franja la **borra**, como ya pasaba cuando dejaba de ser válida.
- Los **horarios que ya existen fuera de la franja** no se tocan ni dan error mientras no se editen (tampoco al listarlos o al desactivarlos con `DELETE`); si alguien edita uno,
  tiene que dejarlo dentro de la franja.
- **Cuadrante:** siempre de 15:00 a 23:00; si hay un horario antiguo fuera, se amplía para verlo, sale el aviso «Hay horarios fuera de la franja de 15:00 a 23:00» y esos bloques van marcados (borde rojo discontinuo).
- **Modal:** `min="15:00"` (y `max="22:59"`) en la hora de inicio y `max="23:00"` en la de fin, y el navegador comprueba la franja antes de enviar con el mismo mensaje.

## Qué hace

- Cabecera: selector de **temporada** (la activa por defecto), filtros **Categoría** y **Equipo** (en el navegador y guardados en la URL con
  `filtros-panel.js`, como Jugadores), «Mostrar inactivos» (activado por defecto en una temporada que aún no ha empezado) y **Nuevo horario**.
- **Cuadrante semanal** (CSS grid): columnas de lunes a viernes (sábado y domingo solo si tienen horarios) y filas de 15 minutos desde la primera
  hora hasta la última (por defecto 16:00–22:00). Cada bloque va de la hora de inicio a la de fin; sin hora de fin ocupa 90 minutos con borde inferior
  discontinuo y el texto «sin hora de fin». El color es por categoría (paleta fija, en el orden del club, con leyenda). Los bloques que se solapan van
  uno al lado del otro; los inactivos, en gris con rayas.
- **Modal** al pulsar un bloque: equipo (solo lectura), día, hora, hora de fin, lugar (texto libre con sugerencias de los lugares usados), Activo,
  **Guardar** y **Borrar** (con confirmación; es un borrado lógico). «Nuevo horario» abre el mismo modal eligiendo equipo; pulsar un hueco vacío lo abre con día y hora.
- Debajo: **Equipos sin horario** (enlaces que abren «Nuevo horario») y una **tabla imprimible**.

## Rutas

| Ruta | Qué |
| --- | --- |
| `GET /admin/horarios?temporadaId=` | El cuadrante. |
| `POST /admin/horarios/guardar` | Guarda en el **borrador**. Campos: `borradorId` o `horarioId` (la fila; sin ninguno es un horario nuevo), `temporadaId`, `equipoId` (alta), `diaSemana`, `hora`, `horaFin`, `lugar`, `activo`. |
| `POST /admin/horarios/borrar` | Marca «se quitará» en el borrador (o elimina una fila nueva): `borradorId` o `horarioId`, `temporadaId`. |
| `POST /admin/horarios/recuperar` | Deshace el «se quitará» (`borradorId`, `temporadaId`). |
| `GET /admin/horarios/cargar` | Vista previa de «Cargar en la app». |
| `POST /admin/horarios/cargar` | Aplica el borrador a los horarios publicados y lo vacía (`sustituir`). |
| `POST /admin/horarios/descartar` | Vacía el borrador. |

Al **cargar** usa la **misma lógica de servicio que la app** (validación de `horaFin`, sesiones futuras, aviso al equipo). El usuario del panel es el nombre
de usuario del panel; `USUARIO_ACTUALIZO_ID` queda a `NULL` (por eso, al avisar, no se excluye a nadie del cuerpo técnico).
Mensaje tras guardar en el borrador: «Guardado en el borrador. No llega a la app hasta que pulses Cargar en la app.» (sin resumen de entrenamientos).

Los textos de la pantalla están en castellano en la plantilla, como el resto de pantallas del panel (el panel no usa ficheros de mensajes).
Los avisos a los equipos sí van en es/ca/en (`avisos_*.properties`). Detalle de reglas y API: [api-app-horarios-entrenamiento.md](api-app-horarios-entrenamiento.md).

## SQL

`sql/2026-12-19_horarios_hora_fin.sql`: `HORA_FIN` en `HORARIOS_ENTRENAMIENTO` y `SESIONES_ENTRENAMIENTO`, y la tabla `HORARIO_AVISOS_PENDIENTES`.
`sql/2026-12-20_horarios_borrador.sql`: la tabla `HORARIOS_BORRADOR` (`HORARIO_ID`, `BORRADO`, `BASE_FECHA_ACTUALIZACION`; ejecutar antes de desplegar el borrador).
`sql/2026-12-21_horarios_borrador_editado.sql`: la columna `HORARIOS_BORRADOR.EDITADO` (0/1, por defecto 0; mejor descartar antes un borrador a medias).

## Solo la temporada activa

Solo se cambia el horario de la **temporada activa** (el borrador es siempre de ella). El servicio (app y carga del borrador) devuelve 400 «Solo se puede cambiar el horario de la temporada activa.»
al editar o borrar un horario de otra temporada. En el panel, una temporada que no es la activa es de **solo lectura**: sin «Nuevo horario», los huecos
y los enlaces de «Equipos sin horario» no abren nada, el modal se abre con los campos deshabilitados y sin Guardar ni Borrar, y arriba sale un aviso.
«Mostrar inactivos» viene activado de entrada si la temporada no tiene ningún horario activo y sí alguno inactivo (los copiados al cerrar la temporada).
Borrar un horario que ya estaba inactivo no retira sesiones ni marca cambio.

## Horas en 24 h, lugar y observaciones

`sql/2026-12-22_entrenamientos_observaciones.sql`: `OBSERVACIONES` en `HORARIOS_ENTRENAMIENTO`, `SESIONES_ENTRENAMIENTO` y `HORARIOS_BORRADOR`.
El modal ya no usa `<input type="time">` (el navegador mostraba AM/PM según el idioma): la hora es un par de desplegables hora/minutos en 24 h
(inicio 15–22, fin 15–23 o «Sin hora de fin», minutos de 5 en 5); un valor antiguo fuera de la lista se conserva al editar. Se mantienen la franja
15:00–23:00, fin > inicio y el máximo de 3 h, y se envía `HH:mm`.
**Lugar**: desplegable «Sin lugar» + las tres opciones + «Otro…» (campo de texto con los lugares antiguos ya usados como sugerencias; un lugar que
no es predefinido se abre como «Otro…» con su texto). **Observaciones**: `textarea` de 3 filas con contador de 500. En el cuadrante, el bloque lleva 📝
(con el texto en el `title`) y la tabla para imprimir tiene la columna «Observaciones».

## Zona del campo y vista por día

`sql/2026-12-23_horarios_zona.sql`: `ZONA` en `HORARIOS_ENTRENAMIENTO` y `HORARIOS_BORRADOR` (con CHECK de los tres valores).
**Modal**: el desplegable «Zona» (Sin zona, Campo entero, Mitad 1, Mitad 2) solo se ve con el lugar `Polideportivo Mutxamel "Els Oms" Fútbol`; con otro se oculta,
se vacía y no se envía (el servidor también la borra). Pulsar una celda vacía del cuadrante rellena el lugar y la zona de la sub-columna.
**Vista Semana**: dentro de cada día hay sub-columnas fijas, solo las que tienen horarios ese día, en este orden: Els Oms Fútbol Mitad 1 (`M1`), Mitad 2 (`M2`),
«Els Oms · sin zona» (`Els Oms`, solo si hay horarios del campo sin zona), Fútbol Sala (`F. Sala`), Hogar Provincial (`Hogar`) y `Otros` (otro lugar o sin lugar).
Un horario de «Campo entero» es un único bloque ancho sobre las dos mitades. Cabecera de dos niveles (día y sub-columna, con el nombre completo en el `title`),
líneas verticales más marcadas entre días que entre sub-columnas. Los horarios que se solapan en una sub-columna van uno al lado del otro y cada equipo mantiene
su carril todo el día (por el orden del club).
**Vista Día**: botones «Semana | Día», selector L M X J V S D (por defecto hoy si tiene horarios), mismas sub-columnas a todo el ancho con filas más altas
(20 px por cada 15 min) y todo el texto del bloque (equipo, franja, duración, lugar, zona, 📝). La vista y el día van en la URL: `?vista=dia&dia=1`.
**Ambas vistas**: la duración sale en cada bloque («1 h», «1 h 30», «sin hora de fin»); las líneas horizontales son fuertes cada hora, medias cada 30 min y suaves
cada 15; las horas van a la izquierda («17:00») y las medias más pequeñas («:30»); los bloques de menos de 1 h 30 llevan un rayado suave sin perder el color de la
categoría. La tabla para imprimir tiene la columna «Zona».

## Bloques por tramos (ancho libre)

Cada bloque ocupa **en cada momento el ancho libre de su sub-columna**: solo, todo el ancho; con otros dos, un tercio; y el ancho cambia a lo largo del
bloque cuando cambia con quién coincide. Lo calcula `static/js/horarios-cuadrante.js` (`tramosDeBloques`), el mismo algoritmo que la app:
1. Orden fijo por hora de inicio y, a igual hora, orden del club (decide quién va a la izquierda en todos los tramos).
2. Tramos cortados por todas las horas de inicio y fin; activos = los que cubren el tramo (uno que acaba a las 18:30 y otro que empieza a las 18:30 no coinciden).
3. Con N activos, 1/N cada uno. Los tramos seguidos del mismo ancho y posición se juntan en un rectángulo (un horario son uno o varios, un «escalón»).
4. Los rectángulos de un horario se ven como una pieza (mismo color, sin separación, `data-horario-id` común, se resaltan a la vez y abren el mismo formulario);
   el texto va en el más grande y el `title` en todos. Los rectángulos de menos de 1/3 de ancho no llevan texto, solo el color y un punto con el estado del borrador.
5. Campo entero cuenta como activo en Mitad 1 y Mitad 2 (como los demás en el reparto) y siempre se pinta a todo el ancho sobre las dos. Sin hora de fin cuenta 90 minutos.

## Cuadrante más legible (presentación)

Solo cambia la presentación; el cálculo de tramos (`tramosDeBloques`), la API y el SQL siguen igual.

**Texto del bloque según su tamaño real.** Se decide después de pintar, con `getBoundingClientRect()` del rectángulo con texto, y se repite con un `ResizeObserver` al cambiar el tamaño de la ventana o del cuadrante:

| Según el sitio real | Texto |
|---|---|
| Cabe el nombre completo (medido) | nombre completo en negrita (a la izquierda) y, debajo, la franja `17:30–19:00` si cabe; si no, solo la hora de inicio; si tampoco, nada |
| No cabe | el código corto del equipo, centrado, y debajo la hora de inicio si cabe |

Sin umbrales fijos de ancho: el nombre completo sale siempre que quepa de verdad. Se mide después de pintar (y se recalcula al cambiar el tamaño y en el modo impresión) con un medidor oculto del texto natural (`.medida`) frente al ancho disponible del rectángulo, quitando el hueco del punto y el aviso; la decisión es la función pura `textoQueCabe(nombre, codigo, cabeNombre)` (y `franjaQueCabe` para la segunda línea). Con menos de 36 px de alto, una sola línea. El código corto sale de la tabla `CODIGOS` de `horarios-cuadrante.js` (función `codigoEquipo`): Prebenjamín `PreB`, Benjamín `B`, Alevín `A`, Infantil `I`, Cadete `C`, Juvenil `J`, Filial `Filial`, Primer Equipo `1er Equipo`, Escuelita `Esc`, Veteranos `Vet`, más `-letra` (`PreB-A`, `B-A`, `J-B`). La categoría se reconoce por el principio del nombre, sin mayúsculas ni tildes (Prebenjamín se comprueba antes que Benjamín); una que no esté en la tabla usa sus 4 primeras letras (`Femenino A` -> `Feme-A`). La letra es la última palabra si es una sola letra (o una letra entre comillas). El código no se recorta nunca con «…»: empieza a 0,8 rem y baja hasta 0,62 rem si no cabe; «1er Equipo» puede partirse por el espacio; si ni así cabe, se ve lo que quepa. Nombre completo en la ficha, la leyenda, la tabla imprimible y el formulario: el código es solo para los bloques.

**Separación entre horarios.** Entre horarios distintos hay siempre 2 px del color de fondo (1 px por cada lado): se consigue con márgenes en los bordes exteriores de cada rectángulo (`calc(x% + 1px)` y `calc(w% - 2px)` a los lados; 1 px arriba y abajo en el primero y el último trozo), no con bordes de color. Los trozos de un mismo horario (`data-horario-id`) quedan pegados: entre dos trozos contiguos no hay margen, y solo en la parte del borde que el otro trozo no cubre (el «escalón») hay una franja blanca de 1 px (`.sep`). Campo entero lleva la misma separación.

**Duración.** Ya no se repite en cada bloque. `DURACION_NORMAL = 90`; si dura otra cosa, etiqueta pequeña abajo a la derecha del último rectángulo («1 h», «2 h», «45 min»); sin hora de fin, «sin fin» y borde inferior discontinuo. La trama de los menores de 1 h 30 se mantiene.

**Marcas del borrador.** Sin etiquetas dentro del bloque ni borde grueso: un punto de 10 px arriba a la derecha del rectángulo con texto (verde Nuevo, naranja Modificado, gris Se quitará; «Se quitará» además en gris y con el nombre tachado). El aviso de «cambiado en la app» es un icono pequeño junto al punto. Si todos los horarios del borrador son nuevos no se pinta ningún punto (ya lo dice la banda amarilla). Con borrador, una línea de leyenda «● Nuevo ● Modificado ● Se quitará» bajo la banda (se oculta al ver lo que hay en la app).

**Ficha al pasar el ratón** (o al enfocar con el teclado) en lugar del `title`: tarjeta flotante junto al bloque, sin capturar el puntero, con equipo y categoría con su color, franja y duración, lugar y zona, observaciones (3 líneas), estado del borrador, «En la app: …» y avisos. Es la misma para todos los trozos de un horario. Al pulsar se abre el formulario. Todo pasa por `escapar(...)`.

**Más espacio.**
- El día se recorta: de la hora en punto anterior al primer inicio a la hora en punto siguiente al último fin de los horarios que se ven en la semana (los inactivos solo si están a la vista); sin horarios, de 15:00 a 23:00. Es el mismo recorte para todos los días de Semana (y para la vista Día) para que las filas cuadren. El formulario sigue permitiendo de 15:00 a 23:00. Función pura `recorteDia`.
- Filas de Semana un 40 % más altas (25 px por cada 15 min); Día, 22 px.
- Mínimo 90 px por sub-columna en Semana (150 en Día); el cuadrante tiene su propio scroll (horizontal y vertical) con la columna de horas fija a la izquierda y las cabeceras de día y sub-columna fijas arriba (`position: sticky`). Los días se separan con una línea gruesa.
- Pulsar un hueco vacío sigue abriendo «Nuevo horario» con ese día y esa hora.

**Leyenda con filtro rápido.** Cada categoría es un botón (`aria-pressed`) con el número de horarios a la vista («Benjamín (6)»). Al marcar una o varias, esas se ven normales y el resto se atenúa (25 % de opacidad, sin ficha, pero se puede pulsar); «Ver todas» quita el filtro. Solo resalta: no oculta ni recoloca nada, así que no cambia tramos ni anchos, y convive con el filtro de Categoría del formulario (que sí oculta). Va en la URL (`?resaltar=Benjamín,Alevín`), también en la vista Día.

**Tests.** El proyecto no tiene infraestructura de tests de JS: las funciones puras (`codigoEquipo`, `letraEquipo`, `nivelTexto`, `etiquetaDuracion`, `recorteDia`, `tramosDeBloques`) están en `horarios-cuadrante.js`, y `HorariosAdminPaginaTest` comprueba que la página y el JS contienen lo anterior.

## Todo el ancho e impresión del cuadrante

**Ancho.** La página va centrada como las demás (`admin-screen-shell`, máximo 1280 px) y solo el cuadrante ocupa todo el ancho de la ventana: `.cuadrante-scroll` sale del ancho de la página con `width: max(100%, calc(var(--ancho-util) - 32px))` y un `margin-left` que lo centra respecto a la ventana (16 px por lado). `--ancho-util` es `document.documentElement.clientWidth` (sin la barra de scroll vertical, no `100vw`, para que la página nunca tenga scroll horizontal) y lo pone el JS al cargar y en `resize`; sin JS, o con una ventana más estrecha que la página, mide lo mismo que la página. Si no cabe con el mínimo de columnas, el scroll horizontal es dentro de su caja, con la cabecera de días y la columna de horas fijas. Al imprimir no se usa el ancho de la ventana (280 mm, sin margen). Las sub-columnas se reparten el espacio (`minmax(90px, 1fr)` en Semana, 150 px en Día) y la columna de horas mantiene su ancho fijo. El texto de los bloques se recalcula al cargar y con el `ResizeObserver`. La banda del borrador deja margen inferior y la línea de la leyenda de puntos ya no sube bajo ella.

**Imprimir** (desplegable «Imprimir» en Semana, botón «Imprimir cuadrante» en Día, o Ctrl+P; ver «Partidos en casa» más abajo para los dos bloques). Sale solo el cuadrante (con filtros y resaltado) del bloque que se imprime en una hoja A4 apaisada: `@page { size: A4 landscape; margin: 8mm; }`, todo lo demás oculto, y un título de una línea «Horarios de entrenamiento · {temporada} · {Semana o día}» (con «(borrador sin cargar)» si lo hay) para Entrenamientos. `print-color-adjust: exact` para los colores; sin sombras ni resaltado; el punto de estado, la etiqueta de duración y el atenuado de la leyenda se mantienen.

Antes de imprimir (`beforeprint`, y desde el botón antes de `window.print()`) el cuadrante pasa a **modo impresión**: ancho fijo de la hoja (280 mm, para que las medidas coincidan con las del papel), sin scroll, sin `sticky` y sin ancho mínimo de columnas (`minmax(0, 1fr)`); el alto de fila lo calcula la función pura `alturaFila(filas)` de `horarios-cuadrante.js` para que el día recortado entero quepa en el alto útil (733 px a 96 ppp, menos el título, las cabeceras y una reserva); se recalculan los textos de los bloques y, si aun así no cupiera, se aplica `zoom`. En `afterprint` se repinta todo como estaba. La tabla «Vista en tabla» ya no se imprime. Comprobado con la impresión a PDF de Chrome: una sola hoja A4 apaisada; Edge usa el mismo motor.

No hay tests de JS en el proyecto: `alturaFila` (p. ej. 16:00–23:00 = 28 filas → 23,1 px) está en `horarios-cuadrante.js` y `HorariosAdminPaginaTest` comprueba la página.

## Dos bloques: Entrenamientos (lunes a viernes) y Partidos en casa

La página tiene dos bloques, uno debajo del otro, para ver de un vistazo la ocupación de los campos. Los dos usan el mismo cuadrante (tramos, código corto, ficha flotante, leyenda con resaltado, vistas Semana / Día, impresión y ancho completo). El código común está en `horarios.html` y `horarios-cuadrante.js`; los filtros de Categoría y Equipo de arriba valen para los dos.

### Bloque Entrenamientos (lunes a viernes)

Lo de siempre (cuadrante semanal, borrador, «Cargar en la app», zonas, observaciones), pero **solo de lunes a viernes** (`DIAS_ENTRENAMIENTO = [1, 2, 3, 4, 5]`). Sábado y domingo no se pintan: si hay horarios **activos** en sábado o domingo, aviso encima del bloque «Hay N horarios de entrenamiento en sábado o domingo que no se muestran aquí» (`#avisoFinDeSemana`, calculado en `HorariosAdminController` sobre el borrador/horarios de la temporada elegida, con los equipos en el `title`; no cambia con el interruptor «Ver lo que hay en la app»). Siguen saliendo en la «Vista en tabla», y el formulario del horario sigue dejando elegir cualquier día.

### Bloque Partidos en casa (solo lectura)

**Qué partidos salen.** Los partidos `local = true`, no cancelados y sin el rival retirado (`RivalRetirado`) de todos los equipos del club, del fin de semana que se ve (de **viernes a lunes**, `FinDeSemana`), oficiales importados y manuales (amistosos). Los de fuera no salen nunca. Los datos los pone `PartidosCasaService.partidosEnCasa(fecha)` con **una sola consulta** (`CoordinacionDao.partidosEntre(viernes, lunes)`, ampliada con campo, categoría, modalidad, orden, club rival y versión de su escudo, origen, jornada y competición; `PartidoCoordinacion` conserva su constructor anterior) y el controlador los pasa a la página como JSON (`partidosJson`, `PartidosCasaResponse` / `PartidoCasaFila`). No hay SQL nuevo ni endpoint nuevo: la flecha del selector recarga la página.

**Selector de fin de semana.** Por defecto `FinDeSemana.viernes(hoy)` (de viernes a lunes, el actual; de martes a jueves, el siguiente). Flechas «‹» y «›» (enlaces `?temporadaId=…&fs=yyyy-MM-dd` de la semana anterior y siguiente, que el JS reescribe para conservar los demás filtros de la URL) y el texto «sáb 19/12 – dom 20/12». `?fs=` es el viernes (cualquier fecha del fin de semana vale; una que no sea fecha se ignora) y es **independiente de la temporada** del selector de arriba. Cabecera: «Partidos en casa · fin de semana del 18 al 21 de diciembre» con el número de partidos (los que pasan los filtros).

**Días.** Siempre sábado y domingo; viernes y lunes solo si ese día hay algún partido en casa, en su orden (vie, sáb, dom, lun): `diasPartidos(partidos)`. Cada día lleva su fecha («Sábado 19/12»).

**Columnas de cada día** (solo las que tienen partido ese día; sin partidos, una columna «Sin partidos» con el texto «Sin partidos en casa»). La clasificación es del servidor (`ColumnaPartidoCasa.de(campo, modalidad)`), el JS solo pinta:

| Columna | Partido en casa… |
|---|---|
| F-11 (`F11`) | en Els Oms (`CampoCartel.esElsOms`) de un equipo de fútbol 11; campo entero |
| F-8 (`F8`) | en Els Oms de un equipo de fútbol 8 o fútbol 5 (o sin modalidad), sin distinguir mitad |
| F. Sala (`SALA`) | en un campo con «sala» o «pabellón» (sin mayúsculas ni tildes) |
| Hogar (`HOGAR`) | en un campo con «hogar provincial» |
| Otros (`OTROS`) | en cualquier otro campo, o sin campo (aunque `esElsOms` dé true para el campo vacío) |

El orden de las comprobaciones es: sin campo → Otros; sala o pabellón → F. Sala; hogar provincial → Hogar; Els Oms → F-11 o F-8 según la modalidad (la de la temporada, con la de `EQUIPO` de respaldo); el resto → Otros.

**Duración** (`finPartidos(partidos)` en `horarios-cuadrante.js`, función pura; constantes `DURACION_F11 = 120`, `DURACION_F8 = 60`, que también valen para Sala, Hogar y Otros). **El campo de Els Oms es uno:** F-11 (entero) y F-8 (media pista) de un día se pasan juntos a `finPartidos`, y Sala, Hogar y Otros por separado, cada uno con su columna. Cada partido llega hasta la hora de inicio del siguiente de **su espacio y su día** (el que empieza después; los que empiezan a la vez no cuentan): si empieza antes de acabar la duración normal, el bloque se acorta; si empieza más tarde, se alarga para ocupar el hueco. El último usa su duración normal. Un partido **sin hora** no se pinta: sale en la lista «Partidos en casa sin hora» (equipo, rival y día, con enlace al partido) debajo del bloque.

**Bloques.** Color de la categoría del equipo, nombre completo si cabe y si no el código corto (`codigoEquipo`), tramos si coinciden dos en la misma columna y la línea de 2 px entre bloques, como en Entrenamientos (el mismo `ajustarTextos`, con la segunda línea «vs {rival}» → solo la hora de inicio → nada). El rival sale sin siglas, como en la app (`NombreRival.corto`, la misma regla que `nombreEquipoCorto` de la app; el sufijo «(Retirado)» no llega a salir porque esos partidos se excluyen).

**Ficha flotante** (al pasar el ratón o enfocar): equipo y categoría, rival con su escudo si lo hay (`/api/public/escudos-rivales/{id}?v=N`), día y hora, campo tal cual viene, competición (`EQUIPOS_FFCV.COMPETICION`, solo en los oficiales) y jornada, «Oficial (FFCV)» o «Amistoso» (por `PARTIDOS.ORIGEN`) y si tiene convocatoria. **Al pulsar** se abre `Calendario/Resultados?partido={id}`, que abre el equipo, baja hasta la fila del partido y la marca (`calendario-resultados.html`). En este bloque no se edita nada.

**Leyenda.** La de arriba resalta los dos bloques a la vez y el contador de cada categoría suma los horarios (de lunes a viernes) y los partidos que se ven.

### Vistas, recorte e impresión

- **Semana:** los dos bloques uno debajo del otro, Entrenamientos primero, los dos a todo el ancho y cada uno con su propio recorte de horas (`recorteDia`): Partidos, de la hora en punto anterior al primer partido a la posterior al último fin (por defecto 9:00–14:00 sin partidos con hora); una sola franja aunque haya mañana y tarde.
- **Día:** el selector sigue siendo L M X J V S D. L–J muestran Entrenamientos; S y D, Partidos en casa; V y L muestran los dos bloques si ese día hay partidos en casa (si no, solo Entrenamientos). El bloque visible ocupa todo el ancho.
- **Imprimir:** en Semana, un desplegable «Imprimir» con **«Imprimir entrenamientos»** e **«Imprimir partidos del fin de semana»**; cada uno imprime solo su bloque en una hoja A4 apaisada a todo el papel (`main.imprime-ent` / `main.imprime-par` en el CSS de impresión). El título de la hoja de partidos es «Partidos en casa · fin de semana del 18 al 21 de diciembre». En Día, el botón «Imprimir cuadrante» imprime lo que se ve (si son los dos bloques, cada uno ocupa la mitad del alto útil de la hoja). Ctrl+P en Semana imprime Entrenamientos como antes.
- **El borrador** solo afecta a Entrenamientos: la banda amarilla y «Ver lo que hay en la app» no cambian nada de Partidos.

La app no se toca (Coordinación → Horarios sigue solo con entrenamientos).

### Tests

- Servicio: `ColumnaPartidoCasaTest` (clasificación de columnas), `PartidosCasaServiceImplTest` (fuera, cancelados y rival retirado no salen; solo viernes a lunes del fin de semana elegido; ficha), `NombreRivalTest`.
- Página: `HorariosAdminPaginaTest` (dos bloques, sin sábado ni domingo en Entrenamientos y aviso, `fs` y flechas, desplegable de imprimir, fallo de BD en partidos).
- JS: no hay ejecutor de JS en Maven. Las pruebas de las funciones puras (`finPartidos`, `diasPartidos`, `etiquetasFinDeSemana`, `recorteDia`) están en `mvc/src/test/js/horarios-cuadrante.test.html`: se abre en un navegador, o `chrome --headless --allow-file-access-from-files --dump-dom horarios-cuadrante.test.html`, y `#resultado` dice «OK n pruebas» o lista los fallos.

### Ajustes posteriores: ancho del bloque de partidos y campo de Els Oms

**Ancho.** Solo el cuadrante de Entrenamientos sale del ancho de la página (`.cuadrante-scroll--ancho`, con la fórmula de `--ancho-util`); el de Partidos en casa (`.cuadrante-scroll` sin la clase) va al ancho normal de la página, centrado como el resto de pantallas. En la vista Día igual: día de partidos, ancho normal; día de entrenamientos, ancho completo. La impresión no cambia (280 mm).

**El campo de Els Oms es uno.** F-11 y F-8 comparten campo, así que el fin de cada partido de Els Oms de un día es el inicio del **siguiente partido de Els Oms**, de F-11 o de F-8 (los que empiezan a la vez no se cortan: dos F-8 a la misma hora son una mitad cada uno y se reparten el ancho). Si no hay siguiente, su duración normal. Los finales y los avisos se calculan con **todos** los partidos del fin de semana (`PLAN_PARTIDOS`), no solo con los que dejan pasar los filtros.

**Avisos** (`avisosCampo(partidosElsOms)` → `{id: [textos]}`, solo para los que tienen; no bloquean nada). Se ven como el icono rojo de «cambiado en la app» en la esquina y como texto rojo en la ficha:
- un F-11 y otro partido de Els Oms empiezan a la misma hora (los dos): «Coincide con {equipo} a las {hora}: el F-11 ocupa el campo entero.»;
- tres o más F-8 a la misma hora: «Hay más de dos partidos de F-8 a la vez.»;
- el partido queda más corto que su duración normal porque el siguiente de Els Oms empieza antes: «Solo {N} min hasta {equipo} a las {hora}.».

La cabecera del bloque suma «⚠ N coincidencias en Els Oms» (partidos con aviso entre los que se ven).

Tests: las 13 pruebas nuevas de `finPartidos` y `avisosCampo` están en `mvc/src/test/js/horarios-cuadrante.test.html`; `HorariosAdminPaginaTest` comprueba que solo el contenedor de entrenamientos lleva `cuadrante-scroll--ancho`.
