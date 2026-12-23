# GET /api/public/app/version

Endpoint público (sin autenticación) que la app consulta al arrancar para saber si debe bloquearse o avisar.

## Respuesta

```json
{
  "minimaAndroid": "1.0.18",
  "minimaIos": "1.0.18",
  "recomendadaAndroid": "1.0.19",
  "recomendadaIos": "1.0.19",
  "urlAndroid": "https://play.google.com/store/apps/details?id=com.mutxamelcf.app",
  "urlIos": "https://apps.apple.com/es/app/mutxamel-cf/id6820570960",
  "temaArranque": null
}
```

- Por debajo de la **mínima** la app se bloquea y manda a la tienda; por debajo de la **recomendada** solo avisa.
- Se configura en `mvc/src/main/resources/application.properties` (`app.version.minima.*`, `app.version.recomendada.*`, `app.url.*`). `app.url.ios` se puede sobrescribir con la variable de entorno `APP_URL_IOS`.
- `temaArranque`: el tema de la pantalla de arranque de hoy (Europe/Madrid) o `null`. La clave va siempre. Valores: `NAVIDAD`, `ANO_NUEVO`, `REYES`, `VERANO`, `DIA_COMUNITAT`, `MOROS_CRISTIANS`, `CANCER_MAMA`; la app trata cualquier otro como sin tema. Sale de la tabla `TEMAS_APP` (Administración General → Temas): el tema que contenga hoy; si se solapan, el de inicio más reciente y, a igualdad, el de mayor ID. Se cachea unos minutos y la caché se vacía al crear, editar o borrar un tema. Ver `docs/temas-app.md`.
- Para probar en DEV: `app.tema-arranque.forzado` (`APP_TEMA_ARRANQUE_FORZADO`), vacía por defecto; con un tema válido se devuelve ese. No va en `application-prod.properties`.
- La pantalla de estado de la app (`EstadoAppService`) marca como "por debajo de la mínima" los dispositivos con una versión anterior a la mínima de su plataforma.

## Valores actuales

| Plataforma | Mínima | Recomendada | Nota |
|---|---|---|---|
| iOS | 1.0.18 | 1.0.19 | 1.0.19 (30) publicada en la App Store; la mínima se queda en 1.0.18 |
| Android | 1.0.18 | 1.0.19 | 1.0.19 (30) publicada en Google Play al 100 %; la mínima se queda en 1.0.18 |

## Regla

La mínima y la recomendada de cada plataforma **solo se suben cuando esa versión ya se puede descargar en su tienda**. En Android, cuando el lanzamiento en producción está al 100 %. Subirlas antes dejaría a los usuarios bloqueados sin poder actualizar.

---

# GET /api/public/app/funciones

Endpoint público (sin sesión, como `/version`) con las funciones que el servidor tiene activadas. La app puede mostrarlas u ocultarlas sin publicar otra versión. No cambia la respuesta de `/version`.

```json
{ "registroFamiliasHabilitado": false }
```

## Registro autónomo de familias ("Soy familiar de un jugador")

Interruptor en `mvc/src/main/resources/application.properties`:

```
app.registro-familias.habilitado=${APP_REGISTRO_FAMILIAS:false}
```

Está **desactivado** hasta que el club dé el visto bueno.

**Para activarlo:** definir `APP_REGISTRO_FAMILIAS=true` en el contenedor y reiniciar. No hace falta desplegar código ni publicar otra versión de la app. Para volver a cerrarlo, quitar la variable (o ponerla a `false`) y reiniciar.

Con el interruptor a `false`:

- `GET /api/public/app/funciones` devuelve `registroFamiliasHabilitado: false` (la app nueva oculta el botón).
- `POST /api/public/solicitudes-familia` responde **409** (no 403: la app 1.0.16 traduce cualquier 403 a "No tienes permiso" y no enseña el mensaje) antes de crear nada (ni cuenta, ni solicitud, ni email, ni consume el límite de intentos). Es lo que ven las versiones 1.0.16 y anteriores, que siguen mostrando el botón; la app muestra el campo `mensaje`:

```json
{
  "estado": "REGISTRO_NO_DISPONIBLE",
  "mensaje": "El registro de familias estará disponible próximamente. Mientras tanto, pide la invitación a tu entrenador o al club."
}
```

- `POST /verificar` y `POST /reenviar-codigo` **siguen funcionando**, para no dejar colgadas las solicitudes que ya estaban a medias.
- No cambian la solicitud desde dentro de la app con sesión (`/api/app/solicitudes-familia`) ni la revisión desde el panel.
