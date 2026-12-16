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
| **Administración General** (antes "Administración de la App"): Usuarios App, Solicitudes de familia, Escudos de rivales, Fondos de carteles, Equipajes, Juego Mutxigol y Equipos FFCV | | | ✅ |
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
