# Permisos del panel web

El panel (`/admin/**`) tiene **tres roles web**: `SUPER`, `ADMIN` y `OFICINA`. El rol web `ENTRENADOR` ya no existe:
los entrenadores trabajan desde la app. La única fuente de la tabla en código es `PermisosPanel.REGLAS`
(la usan `SecurityConfig` y el login); el menú está en `templates/admin/cabeceraAdmin.html` con `sec:authorize`.

## Tabla

| Zona | OFICINA | ADMIN | SUPER |
|---|:-:|:-:|:-:|
| **Administración Deportiva:** Dashboard deportivo (`/admin/admin`), Jugadores, Familiares, Equipos, Cuerpo técnico (también fusionar), Reparto de jugadores, Historial de temporadas, Categorías por edad, Festivos | | ✅ | ✅ |
| Administración Deportiva → **Nueva temporada** | | | ✅ |
| **Administración Económica:** Pagos de jugadores, Asignar cuotas, Cuotas por temporada, Morosidad y todo lo que usan (`/admin/pagos/**`, `/admin/pagos/api/**`, exportaciones) | ✅ | | ✅ |
| Administración Económica → **Temporadas** (`/admin/pagos/temporadas/**`) | | | ✅ |
| **Calendario/Resultados** con sus importaciones (`/admin/calendario-resultados/**`, `/admin/ffcv/**`: partidos, clasificaciones, veteranos, acta) | | ✅ | ✅ |
| **Noticias** (`/admin/noticias/**`) | ✅ | ✅ | ✅ |
| **Administración General** (antes "Administración de la App"): Usuarios App, Solicitudes de familia, Escudos de rivales, Fondos de carteles, Equipajes, Juego Mutxigol, Temas (`/admin/temas/**`) y Equipos FFCV | | | ✅ |
| **Equipos FFCV** por URL (`/admin/equipos-ffcv/**`): no sale en el menú de ADMIN, pero entra desde los enlaces de "equipo sin relacionar" de las importaciones | | ✅ | ✅ |

- **Por defecto** cualquier ruta de `/admin/**` que no esté en la tabla es **solo SUPER** (SEC-03): una pantalla nueva
  no queda abierta por descuido. Para abrirla a otros roles hay que añadirla a `PermisosPanel.REGLAS`.
- Sin permiso: 403 con la página `templates/error/403.html` (con la cabecera del panel).
- Rutas de cada pantalla (GET, POST, AJAX, exportaciones): ver las reglas de `PermisosPanel.REGLAS`.

## Entrada al panel

Tras el login: SUPER y ADMIN → `/admin/admin`; OFICINA → `/admin/pagos`. Si el usuario venía de una URL guardada a la
que su rol tiene acceso, va a esa. `/admin` redirige igual, y el escudo de la cabecera lleva a la misma pantalla.

## Usuarios

Tabla `USUARIOS` (`sql/2026-12-18_usuarios_panel.sql`, ya ejecutado):

| Usuario | Rol | Contraseña inicial |
|---|---|---|
| `oficina` | OFICINA | igual que el usuario |
| `admin` | ADMIN | igual que el usuario |
| `super` | SUPER | igual que el usuario |

El resto de usuarios antiguos quedan con `ACTIVO = 0` (no se borran). Un usuario con `ACTIVO = 0` no puede entrar: el
login falla igual que con credenciales incorrectas (no se dice si existe) y en el log queda "usuario desactivado".

### Desactivar o activar un usuario

```sql
UPDATE USUARIOS SET ACTIVO = 0 WHERE USUARIO = '...'; COMMIT;   -- desactivar
UPDATE USUARIOS SET ACTIVO = 1 WHERE USUARIO = '...'; COMMIT;   -- activar
```

Los cambios valen en el siguiente login (una sesión ya abierta sigue hasta que caduque).

### Cambiar una contraseña

Se guarda cifrada con BCrypt. Genera el hash (por ejemplo con `new BCryptPasswordEncoder().encode("nueva")` o una
herramienta BCrypt con coste 10, prefijo `$2a$10$`) y:

```sql
UPDATE USUARIOS SET PASSWORD = '<hash>' WHERE USUARIO = '...'; COMMIT;
```

Los datos que guardan el nombre de usuario del panel (`CREADO_POR_PANEL` de festivos, log de importaciones…) siguen
funcionando igual.

## Sesión caducada e imágenes grandes (mensajes del panel)

Las pantallas del panel que guardan por `fetch` (Jugadores, Cuerpo técnico, Noticias) usan el ayudante
`/js/panel-fetch.js`, que siempre acaba enseñando un mensaje en el sitio de cada pantalla (`mensajeModal`, la alerta
principal...); nunca queda un error solo en la consola.

| Qué pasa | Qué responde el servidor (peticiones del JavaScript) | Qué ve el usuario |
|---|---|---|
| Foto mayor que `spring.servlet.multipart.max-file-size` (8 MB) | `SubidaDemasiadoGrandeAdvice`: 413 con `{"error":"La imagen pesa demasiado (máximo N MB)."}`; N es el máximo de la pantalla (5 MB en Jugadores y Cuerpo técnico, 2 MB en Noticias) o, si no se conoce, el de `max-file-size` | ese texto |
| Token CSRF que ya no vale (sesión caducada, panel abierto en otra pestaña) | `PanelAccessDeniedHandler`: 403 con `{"error":"La sesión ha caducado o se ha abierto en otra pestaña. Recarga la página (F5) y vuelve a intentarlo.","sesionCaducada":true}` | el texto y un enlace «Recargar» |
| Falta de permisos del rol | 403 con `{"error":"No tienes permiso para hacer esto."}` | ese texto |
| Respuesta que no es JSON (413 cortado, 403 sin cuerpo, redirección al login, 5xx, conexión cortada) | — | el ayudante construye el mensaje según el estado: «La imagen pesa demasiado.», sesión caducada, «Error del servidor. Inténtalo de nuevo.» o «No se ha podido enviar. Comprueba la conexión…» |

Una petición se considera «del JavaScript» si lleva `X-Requested-With: XMLHttpRequest`, la cabecera `X-CSRF-TOKEN` o un
`Accept` con JSON (`PeticionAjax`). Las navegaciones normales se quedan como estaban (403 sin cuerpo, 413 vacío, y la
redirección de Fondos de carteles). Las reglas de permisos y `/api/app/**` no cambian.

`server.tomcat.max-swallow-size=30MB` (≥ `max-request-size`) hace que Tomcat lea el resto de una subida que pasa del
límite; sin eso cortaba la conexión y el navegador no recibía el 413.

**Antes de enviar**, en Jugadores, Cuerpo técnico y Noticias: el `<input type="file">` solo acepta JPEG, PNG y WEBP
(`accept="image/jpeg,image/png,image/webp"`) y lleva el máximo en `data-max-bytes`, rellenado por el servidor
(`tamanoMaximoImagen` en el modelo, de `AdminViewSupport`). Un tipo no admitido (p. ej. HEIC del iPhone) da «Usa una foto
JPEG, PNG o WEBP.» y no se envía. Una foto JPEG/PNG/WEBP que pasa del máximo se reduce en el navegador (lado mayor 1600 px,
JPEG con calidad 0,85, bajando el lado si hace falta) con el aviso «La foto se ha reducido para subirla.»; si ni así cabe,
sale «La foto pesa X MB; el máximo es N MB.».

**Proxy (nginx):** en el repo no hay configuración de nginx. Hay que comprobar en el VPS que `client_max_body_size` sea al
menos `26m` (igual a `max-request-size`); si es menor (el valor por defecto de nginx es 1 MB), nginx devuelve su propio
413 antes de llegar a la aplicación y el panel enseñará «La imagen pesa demasiado.» sin el máximo concreto.
