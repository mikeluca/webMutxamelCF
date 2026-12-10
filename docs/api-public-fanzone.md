# Fan Zone: la canción del club (API pública)

La pestaña **Fan Zone** de la app enseña la canción del club encima de los juegos de Mutxigol. No pide sesión.

## GET /api/public/fanzone/cancion

```json
{
  "titulo": "Canción del Mutxamel CF",
  "autor": "…",
  "audioUrl": "/media/cancion-club.mp3?v=3fa91c07be",
  "spotifyUrl": "https://open.spotify.com/track/060mTPvQzevgxY2BhnpWO8",
  "youtubeUrl": "https://youtu.be/yTXycnKQuAk",
  "letra": "Primera estrofa…\n\nSegunda…"
}
```

| Campo | Cuándo viene |
|---|---|
| `titulo`, `audioUrl` | siempre |
| `autor` | si `fanzone.cancion.autor` no está vacío |
| `spotifyUrl`, `youtubeUrl` | si su propiedad no está vacía |
| `letra` | si existe `cancion-club-letra.txt` y no está vacío |
| `duracionSegundos` | **no se envía**: sacarla del MP3 pediría una librería nueva. La app usa la duración que da el reproductor. |

- `audioUrl` es **relativa** al servidor (la app la completa con `https://api.mutxamelcf.es`). `v` es un hash corto del contenido del audio: si se sustituye el fichero, la dirección cambia y la app no usa una copia vieja.
- **404** si no existe `cancion-club.mp3`: la app oculta la tarjeta sin mostrar ningún error.
- `Cache-Control: public, max-age=300` (5 minutos), como el ranking del juego.
- Los ficheros se leen **una vez al arrancar**; para ver un cambio hay que desplegar (o reiniciar).

## El audio: GET /media/cancion-club.mp3

Servido sin sesión por el manejador de recursos de Spring (`/media/**` → `classpath:/static/media/`), con `Cache-Control: public, max-age=86400` (1 día). Atiende **rangos de bytes**: `Range` responde `206 Partial Content` con `Accept-Ranges: bytes` y `Content-Type: audio/mpeg`. El reproductor de iOS lo necesita para empezar a sonar y para saltar a otro punto (lo cubre `MediaEstaticosTest`).

## Dónde van los ficheros y cómo cambiar la canción

Todo en `mvc/src/main/resources/static/media/`:

- `cancion-club.mp3`: el audio.
- `cancion-club-letra.txt`: la letra, en UTF-8, con una línea en blanco entre estrofas. Opcional.

Título, autor y enlaces, en `application.properties`:

```properties
fanzone.cancion.titulo=Canción del Mutxamel CF
fanzone.cancion.autor=
fanzone.cancion.spotify=https://open.spotify.com/track/060mTPvQzevgxY2BhnpWO8
fanzone.cancion.youtube=https://youtu.be/yTXycnKQuAk
```

> **Tildes en el título o el autor:** `application.properties` se lee como **ISO-8859-1**, así que una tilde literal guardada en UTF-8 sale rota en la app ("CanciÃ³n"). Escribe los caracteres no ASCII con escapes `\uXXXX`, por ejemplo `fanzone.cancion.titulo=Canci\u00f3n del Mutxamel CF` (`\u00f3` = ó, `\u00e1` = á, `\u00e9` = é, `\u00ed` = í, `\u00fa` = ú, `\u00f1` = ñ). Un test (`PropiedadesAsciiTest`) falla si algún valor de `application*.properties` lleva caracteres no ASCII; solo los comentarios pueden llevar tildes.

**Para cambiar la canción:** sustituir el `.mp3` **con el mismo nombre** (y la letra, si cambia), desplegar; la versión (`v`) cambia sola.

Formato recomendado: **MP3 de 192 kbps** o AAC, de **3 a 6 MB** (se transmite en streaming por datos móviles).

## Derechos

El club conserva por escrito la cesión de derechos de la canción por parte de su autor. Si cambia la canción o el autor, conviene renovar esa cesión antes de subir el fichero.
