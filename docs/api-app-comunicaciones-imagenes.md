# Imágenes en las comunicaciones a equipos y categorías

Una comunicación a equipos o a categorías puede llevar de 0 a 3 imágenes. Las privadas (chat) **no** admiten imágenes.

SQL: `sql/2026-12-16_comunicacion_imagenes.sql` (tabla `COMUNICACION_IMAGENES`, con permisos y sinónimo, y `ON DELETE CASCADE` desde
`COMUNICACIONES`). Ejecutarlo en DEV y en PRO **antes** de desplegar.

## Crear con imágenes

`POST /api/app/comunicaciones` acepta dos formatos, en la misma ruta:

| Content-Type | Cuándo |
|---|---|
| `application/json` | Como siempre (`ComunicacionRequest`). Sin imágenes. Lo sigue usando la app 1.0.17. |
| `multipart/form-data` | Con imágenes. |

En el multipart:

- Parte `datos`: el **mismo JSON** de `ComunicacionRequest` (`titulo`, `contenido`, `equipoIds`, `categorias`).
  Si hay imágenes, `contenido` puede ir vacío.
- Partes `imagenes`: de 0 a 3, todas con el mismo nombre de parte (`imagenes`). Su orden de envío es el orden en que se
  guardan (`orden` 1, 2, 3).

```
POST /api/app/comunicaciones
Content-Type: multipart/form-data; boundary=...

--...
Content-Disposition: form-data; name="datos"
Content-Type: application/json

{"titulo":"Entreno","contenido":"","equipoIds":[5]}
--...
Content-Disposition: form-data; name="imagenes"; filename="a.jpg"
Content-Type: image/jpeg

<bytes>
--...
```

Respuesta `201` con la comunicación creada, incluido `imagenes: [{id, orden, ancho, alto}]`.

### Límites y validación

| Caso | Respuesta |
|---|---|
| Más de 3 imágenes | `400` "Una comunicación admite como máximo 3 imágenes" |
| Una imagen de más de 8 MB | `400` (si el servidor la corta antes por el límite de subida, `413`) |
| Un archivo que no es imagen, vacío o estropeado | `400` "El archivo no es una imagen válida…" |
| WebP o HEIC | `400` "…envíala como JPEG o PNG" (ver abajo) |
| Una privada (`destinatariosIds`) con imágenes | `400` "Los mensajes privados no admiten imágenes" |
| Parte `datos` que no es JSON | `400` |
| Sin permiso para escribir a esos equipos / categorías | `403`, como siempre |

- Se comprueba el **contenido** del archivo (lo lee ImageIO): ni el nombre ni el `Content-Type` cuentan.
- **Formatos que lee el servidor: JPEG y PNG.** ImageIO del JDK no lee WebP ni HEIC y no se ha añadido ninguna
  librería: la app tiene que convertirlas a JPEG antes de enviarlas.
- Más de unos 40 megapíxeles se rechaza (para no agotar la memoria al decodificar).
- `spring.servlet.multipart.max-file-size=8MB` y `max-request-size=26MB` (3 × 8 MB más el JSON).

### Procesado

Cada imagen se procesa en el servidor antes de guardarla:

1. Se **gira según la orientación EXIF** para que quede derecha.
2. Se **reduce a 1600 px de lado mayor** como mucho (nunca se amplía).
3. Se guarda como **JPEG de calidad 0,85**. Al recodificarla se pierden **todos los metadatos** (EXIF, ubicación GPS,
   miniaturas incrustadas…). Un PNG con transparencia queda sobre fondo blanco.
4. Se guardan `ANCHO`, `ALTO` (ya procesados) y `TAMANO_BYTES`.

### Transacción y push

Comunicación, destinatarios, notificaciones internas e imágenes se guardan **en la misma transacción**: si falla
cualquier imagen, no queda nada guardado y **no se envía ningún push** (el push sale después del commit).

Texto del push (y de la notificación de la bandeja): el texto de siempre. Si hay imágenes y el texto está **vacío o tiene
menos de 4 caracteres**:

| Idioma | 1 imagen | 3 imágenes |
|---|---|---|
| es | 📷 Imagen | 📷 3 imágenes |
| ca | 📷 Imatge | 📷 3 imatges |
| en | 📷 Image | 📷 3 images |

El push **no lleva la imagen**: es privada.

Una comunicación con imágenes y sin texto guarda `CONTENIDO` = un espacio (Oracle trata `''` como `NULL`); la app debe
tratar un contenido en blanco como "sin texto".

## Leer las imágenes

- `GET /api/app/comunicaciones/{id}` (detalle) y las listas (`GET /api/app/comunicaciones`, `/enviadas`) llevan
  `imagenes: [{id, orden, ancho, alto}]`, vacío si no hay. En las listas se piden con una sola consulta.
- `GET /api/app/comunicaciones/{id}/imagenes/{imagenId}` devuelve el JPEG.
  - Solo a quien puede ver la comunicación (la misma regla que `GET /{id}`: destinatarios por equipo/categoría, el
    autor, coordinación y `ADMIN_APP`). Para cualquier otro, o si no existe, `404`. Sin sesión, `401`; una cuenta sin
    roles, `403`, como el resto de `/api/app/**`.
  - `Cache-Control: private, max-age=86400` y `ETag`; con `If-None-Match` igual, `304`. La imagen de un id no cambia.
  - `?ancho=400`: una **miniatura** de ese ancho (se reduce al vuelo, nunca se amplía; máximo 1600), con su propio ETag.
    `ancho` menor que 1 → `400`.

## Borrado y purga

Las imágenes dependen de la comunicación con `ON DELETE CASCADE`: se van con `DELETE /api/app/comunicaciones/{id}`,
con la purga automática de comunicaciones antiguas (`PurgaComunicacionesDao`) y con cualquier otro borrado de la fila.
La limpieza de cuentas (`LimpiezaCuentaAppDao`) no borra comunicaciones (las publicadas cuentan como actividad y
bloquean la eliminación), así que no se ve afectada.
