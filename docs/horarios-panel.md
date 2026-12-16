# Horarios de entrenamiento en el panel (`/admin/horarios`)

Pantalla de **Administración Deportiva** (menú, junto a Festivos). Acceso: **SUPER y ADMIN** (ver `PermisosPanel`); OFICINA recibe 403.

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
| `POST /admin/horarios/guardar` | Crea (sin `id`) o edita. Campos: `id`, `temporadaId`, `equipoId` (alta), `diaSemana`, `hora`, `horaFin`, `lugar`, `activo`. |
| `POST /admin/horarios/borrar` | Desactiva el horario (`id`, `temporadaId`). |

Usa la **misma lógica de servicio que la app** (validación de `horaFin`, sesiones futuras, aviso al equipo). El usuario del panel es el nombre
de usuario del panel; `USUARIO_ACTUALIZO_ID` queda a `NULL` (por eso, al avisar, no se excluye a nadie del cuerpo técnico).
Mensaje tras guardar: «Horario guardado. Sesiones actualizadas: N, borradas: N, canceladas: N. El equipo recibirá el aviso en unos minutos.»

Los textos de la pantalla están en castellano en la plantilla, como el resto de pantallas del panel (el panel no usa ficheros de mensajes).
Los avisos a los equipos sí van en es/ca/en (`avisos_*.properties`). Detalle de reglas y API: [api-app-horarios-entrenamiento.md](api-app-horarios-entrenamiento.md).

## SQL

`sql/2026-12-19_horarios_hora_fin.sql`: `HORA_FIN` en `HORARIOS_ENTRENAMIENTO` y `SESIONES_ENTRENAMIENTO`, y la tabla `HORARIO_AVISOS_PENDIENTES`.

## Solo la temporada activa

Solo se cambia el horario de la **temporada activa**. El servicio (app y panel) devuelve 400 «Solo se puede cambiar el horario de la temporada activa.»
al editar o borrar un horario de otra temporada. En el panel, una temporada que no es la activa es de **solo lectura**: sin «Nuevo horario», los huecos
y los enlaces de «Equipos sin horario» no abren nada, el modal se abre con los campos deshabilitados y sin Guardar ni Borrar, y arriba sale un aviso.
«Mostrar inactivos» viene activado de entrada si la temporada no tiene ningún horario activo y sí alguno inactivo (los copiados al cerrar la temporada).
Borrar un horario que ya estaba inactivo no retira sesiones ni marca cambio.
