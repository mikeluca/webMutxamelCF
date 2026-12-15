# Codificación de textos: qué va en UTF-8 y qué con `\uXXXX`

## La regla

| Ficheros | Codificación | Por qué |
| --- | --- | --- |
| `mvc/src/main/resources/application*.properties` | **ASCII**: las tildes y las eñes van con `\uXXXX` | Spring Boot los lee como **ISO-8859-1**. Un valor guardado en UTF-8 sale roto ("Canci**Ã³**n"). Solo los **comentarios** pueden llevar tildes. |
| `messages*.properties` | UTF-8 | Los carga el `MessageSource` de Spring Boot (`spring.messages.encoding` por defecto: UTF-8). |
| `emails/emails_*.properties` | UTF-8 | `PlantillasEmail` los lee con `new InputStreamReader(…, UTF_8)`. |
| `service/.../i18n/avisos_*.properties` | UTF-8 | `TextosAvisos` los lee con un lector UTF-8. |
| Código Java, plantillas Thymeleaf, SQL, docs | UTF-8 | `project.build.sourceEncoding` y `project.reporting.outputEncoding` = UTF-8 en el `pom.xml`. |
| El CSV de la FFCV | windows-1252 | Es como lo exporta la FFCV (`FfcvCsvParser`, a propósito). |

Escapes más usados: `á` á · `é` é · `í` í · `ó` ó · `ú` ú · `ñ` ñ · `ü` ü · `à` à · `è` è · `ò` ò · `ç` ç · `·` · · `\u00a1` ¡

Ejemplo: `fanzone.cancion.titulo=\u00a1El Mutxamel se siente!`.

## Los tests que lo guardan

- `PropiedadesAsciiTest`: falla si alguna línea que no sea comentario (`#` o `!`) de `application*.properties` tiene un carácter no ASCII (dice fichero y línea y que hay que usar `\uXXXX`), y comprueba que el título de la canción sale bien en la propiedad y en `GET /api/public/fanzone/cancion`.
- `TextosUtf8Test` y `PlantillasEmailUtf8Test`: los ficheros de textos son UTF-8 válido, sin BOM y sin texto mal codificado, y una clave con tilde de cada uno (`messages_es`, `avisos_es`, `emails_es`) se lee bien.

## En el código

- Toda conversión entre bytes y texto lleva el juego de caracteres explícito (`StandardCharsets.UTF_8`): `new String(bytes, …)`, `getBytes(…)`, `InputStreamReader(…, UTF_8)`, `Properties.load(Reader)` (nunca `load(InputStream)`, que es ISO-8859-1).
- Las respuestas de texto declaran el charset (`new MediaType("text", "plain", UTF_8)`, `text/csv` con UTF-8) y los emails se montan con `new MimeMessageHelper(mensaje, true, "UTF-8")`.
- El contenedor arranca con `-Dfile.encoding=UTF-8` (Dockerfile): con Java 17 la codificación por defecto depende del sistema del contenedor.
