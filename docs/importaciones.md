# Guía de importaciones de datos externos

Todas se hacen **subiendo un fichero**, en dos pasos (vista previa y confirmar), desde el panel web (SUPER y ADMIN) o desde
la app (solo `ADMIN_APP`). El servidor nunca descarga nada por su cuenta. Detalle de las rutas de la app en
[api-app-admin-ffcv.md](api-app-admin-ffcv.md).

| Qué | Fichero | De dónde se saca | Panel web | App |
| --- | --- | --- | --- | --- |
| Partidos de la FFCV | `LstPartidos.csv` | intranet de la FFCV | Calendario/Resultados › Importar partidos FFCV | `/api/app/admin/ffcv/partidos/**` |
| Clasificaciones de la FFCV | `ListadoClasificaciones.xlsx` | intranet de la FFCV | `/admin/ffcv/clasificaciones` | `/api/app/admin/ffcv/clasificaciones/**` |
| Clasificación de veteranos (LVCA) | página `.html` guardada | https://ligaveteranosalicante.es/scoretable/ con **Guardar como… → Página web** | bloque "Clasificación de veteranos (LVCA)" de `/admin/ffcv/clasificaciones` | `/api/app/admin/ffcv/veteranos/**` |

## Clasificación de veteranos (LVCA)

- La página guardada solo trae la competición activa al guardar: **guárdala con la pestaña Liga activa y, si quieres la Copa, guárdala otra vez con la pestaña Copa activa e impórtala aparte**.
- Dos formatos (el parser detecta cuál): el nuevo (`div.lvca-app`, `table.lvca-standings`; columnas por el texto de la cabecera) y el antiguo (`/scoretable/`, pestañas y `table.scoretable-tbl`).
- Nombres: la Liga se guarda como "Liga Veteranos Ciudad de Alicante" y la Copa como "Copa grupo C" (el `<h2>` del grupo es solo "Grupo C"; el parser antepone "Copa " para sustituir la ya guardada y no crear otra). Esa regla está en `ClasificacionLvcaParser.nombreCompeticion`.
- Solo se importan las tablas en las que aparece el Mutxamel (la Liga y el grupo de la Copa donde juega); van al equipo `Veteranos`,
  una clasificación por competición. Al confirmar se sustituye solo la competición importada.
- Jornada: la que dice la web ("Tras la jornada 8"); si no la da (formato antiguo, o "Aún sin partidos" en la Copa) se guarda el máximo de PJ de la tabla (0 = sin partidos todavía).
- Los rivales sin club en "Escudos de rivales" se crean sin escudo; hay que subirlo después. Los que ya existen (por nombre
  o alias) se reutilizan.
- Si el equipo `Veteranos` no existe, la importación da un error claro: créalo antes en Equipos.
- No hace falta SQL: un equipo ya podía tener varias clasificaciones (la tabla no restringe por equipo).
- La clasificación pública del equipo trae todas sus competiciones (`competiciones`); la principal sigue en los campos de
  siempre.
