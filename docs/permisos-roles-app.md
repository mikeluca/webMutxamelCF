# Roles de la app y permisos

Roles de `ROLES_APP`: `JUGADOR`, `FAMILIAR`, `ENTRENADOR`, `COORDINADOR`, `RETRANSMISION`, `RRSS` y `ADMIN_APP`.
Una cuenta puede tener varios. `COORDINADOR`, `RETRANSMISION` y `RRSS` son roles **sin persona** (no atan la cuenta a una
ficha); `ADMIN_APP` solo lo concede el panel web (SUPER).

- **RETRANSMISION**: solo el partido en directo del Primer Equipo.
- **RRSS**: solo las imágenes para redes (previa, resultados y carteles del Primer Equipo y del Filial) y sus
  recordatorios (jueves 18:00 y lunes 09:00, si no están generadas; si no hay ninguna cuenta con RRSS, van a `ADMIN_APP`).
- **ADMIN_APP**: acceso a **toda** la API de la app (`/api/app/**`). Lo que depende de tener jugadores o familiares
  vinculados (Mis jugadores, justificar ausencias, convocatoria de "mi jugador", Mi ficha) no aplica si la cuenta no los tiene:
  la comprobación es el vínculo, no el rol.

Toda ruta de `/api/app/**` (salvo las de `AccesoCuentaSinRoles.RUTAS_SIN_ROL`) exige tener **algún** rol; `RRSS` cuenta.

## Tabla función × rol

`✔` acceso · `—` 403 · `(v)` solo con el jugador/familiar vinculado (el rol no basta) · `(eq)` solo equipos que gestiona

| Función (rutas) | JUGADOR | FAMILIAR | ENTRENADOR | COORDINADOR | RETRANSMISION | RRSS | ADMIN_APP | Comprobación |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Partido en directo (`/partido-en-vivo/**`) | — | — | — | — | ✔ | — | ✔ | `PartidoEnVivoServiceImpl.validarRolRetransmision` |
| Imágenes para redes: previa y resultados, carteles Primer Equipo y Filial (`/imagenes-redes/**`) | — | — | — | — | — | ✔ | ✔ | `EquipoGestionDao.esRrssOAdmin` |
| Recordatorios de imágenes (push + bandeja) | — | — | — | — | — | ✔ (recibe) | ✔ (recibe si no hay RRSS) | `EquipoGestionDao.obtenerRrss` / `obtenerAdministradoresApp` |
| Calendario, partidos, convocatorias, entrenamientos, horarios, estadísticas, dorsal/posición, resumen de temporada, equipaciones | — | — | ✔ (eq) | ✔ | — | — | ✔ | `puedeGestionarEquipo`, `gestionaAlgunEquipo` |
| Horario semanal: crear, editar y borrar (`POST/PUT/DELETE /horarios-entrenamiento`, [api-app-horarios-entrenamiento.md](api-app-horarios-entrenamiento.md)); consultarlo sigue como el calendario | — | — | solo consulta (eq) | ✔ | — | — | ✔ | `esCoordinadorOAdmin` |
| Periodos festivos (`/periodos-festivos`, [periodos-festivos.md](periodos-festivos.md)): gestionarlos (GET, POST, PUT y DELETE; un coordinador recibe 403 «Los festivos los gestiona ahora el administrador de la app.»); verlos en el calendario lo puede cualquier cuenta; `/categorias-edad` sigue abierto a la coordinación | — | — | — | — | — | — | ✔ | `esAdminApp` (solo `ADMIN_APP`) |
| Temas de la app (`/api/app/admin/temas`, [temas-app.md](temas-app.md)) | — | — | — | — | — | — | ✔ | `esAdminApp` |
| Coordinación / fin de semana, recordatorio a entrenadores | — | — | — | ✔ | — | — | ✔ | `esCoordinadorOAdmin` |
| Invitados y aprobación de invitaciones a otros equipos | — | — | ✔ (eq) | ✔ | — | — | ✔ | `esCoordinadorOAdmin` + `puedeGestionarEquipo` |
| Reparto de jugadores en equipos (nueva temporada) | — | — | — | ✔ | — | — | ✔ | `esCoordinadorOAdmin` |
| Continuidad: altas de prueba | — | — | — | ✔ | — | — | ✔ | `esCoordinadorOAdmin` |
| Solicitudes de acceso de familias: pedir | — | ✔ (cualquier cuenta) | | | | | | `SolicitudFamiliaServiceImpl` |
| Solicitudes de acceso de familias: revisar | — | — | ✔ (eq) | ✔ | — | — | ✔ | `esCoordinadorOAdmin` / `gestionaAlgunEquipo` |
| Comunicaciones: ver, crear, avisos a equipos y a categorías, mensajes a cualquiera | — | — | ✔ (a sus equipos, sin categorías) | ✔ | — | — | ✔ | `ComunicacionServiceImpl` (`esAdmin`, `esCoordinador`) |
| Moderación (reportes de mensajes) | — | — | — | — | — | — | ✔ | `ModeracionServiceImpl` |
| Estado de la app, cuentas pendientes, invitar usuarios desde la app | — | — | — | — | — | — | ✔ | `UsuarioAppService.exigirAdminApp` |
| Usuarios de la app: listar con filtros, invitar, editar nombre y vínculos, reenviar, activar, desactivar, eliminar invitaciones (`/admin/usuarios/**`, [api-app-admin-usuarios.md](api-app-admin-usuarios.md)) | — | — | — | — | — | — | ✔ | `UsuarioAppService.*DesdeApp` (más reglas: no desactivarse, no tocar a otro ADMIN_APP, no asignar ADMIN_APP) |
| Importar los datos de la FFCV: partidos, clasificaciones y clasificación de veteranos (`/admin/ffcv/**`, [api-app-admin-ffcv.md](api-app-admin-ffcv.md)) | — | — | — | — | — | — | ✔ | `UsuarioAppService.exigirAdminApp` |
| Juego de Mutxigol: perfil, alias, equipación y guardar puntuaciones (`/juego/**`, [api-app-juego.md](api-app-juego.md)); el ranking `/api/public/juego/ranking` es público | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | cualquier cuenta con algún rol (`AccesoCuentaSinRoles`); el ranking, sin sesión |
| Moderar el juego de Mutxigol: perfiles con nombre y email, cambiar alias, ocultar del ranking, borrar puntuaciones (`/admin/juego/**`, y en el panel web `/admin/juego-mutxigol`, SUPER y ADMIN) | — | — | — | — | — | — | ✔ | `UsuarioAppService.exigirAdminApp` |
| Mis jugadores, justificar ausencias, responder convocatoria, Mi ficha | (v) | (v) | — | — | — | — | (v) | `UsuarioAppVinculoDao.tieneVinculoConJugador` |
| Inicio: "Tu próximo partido" (`/inicio/proximos-partidos`) y Pendientes (`/pendientes`), [api-app-inicio-pendientes.md](api-app-inicio-pendientes.md) | ✔ (v) | ✔ (v) | ✔ (eq) | ✔ | ✔ | ✔ | ✔ | cualquier cuenta con algún rol; cada grupo de Pendientes solo sale si el rol lo permite (`PendientesServiceImpl`: jugador y familia, lista vacía) y el próximo partido es solo el de la propia cuenta y sus hijos (`InicioAppServiceImpl`); coordinación solo recibe los equipos que entrena |
| Perfil, notificaciones, preferencias, idioma, dispositivos | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | cualquier cuenta con sesión |

## Dónde se trata RRSS como rol "con acceso" o "que mantiene la cuenta"

- `CuentaSinJugadoresDaoImpl`: una cuenta con `RRSS` (como con `RETRANSMISION`) no es una "cuenta sin jugadores" que se desactive.
- `AccesoCuentaSinRoles`: cuenta como rol (la `authority` `ROLE_RRSS` basta).
- `ComunicacionesService.SECCIONES_DE_ROL`: email de cuenta activada con la sección `rol.RRSS`.
- `UsuarioAppServiceImpl`: `RRSS` es un rol sin persona (invitar, editar y quitar vínculos; panel y app).
- Panel web (`admin/usuarios-app.html`): check "Redes sociales (imágenes para redes)" al invitar y al editar.
- Estado de la app y listado del panel: salen los códigos de rol tal cual (`RRSS`), sin lista cerrada.

## SQL

`sql/2026-11-20_rol_rrss.sql`: inserta `ROLES_APP` (`CODIGO = 'RRSS'`, `NOMBRE = 'Redes sociales'`). Ejecutado en DEV y PRO el 20/11/2026.

`sql/2026-11-24_juego_mutxigol.sql`: tablas `JUEGO_PERFILES` y `JUEGO_PUNTUACIONES` del juego de Mutxigol (ya ejecutado).
