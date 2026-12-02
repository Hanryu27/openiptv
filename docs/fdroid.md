# Publicación en F-Droid

F-Droid compila la app desde el código y, como el APK es reproducible (D55, D58), publica **el APK firmado por el autor** que está en GitHub Releases: compila el suyo, comprueba que coincide byte a byte con el publicado y distribuye este. Así, quien instale desde GitHub puede actualizar desde F-Droid y al revés, porque la firma es la misma.

## Qué hay en el repositorio

- `fastlane/metadata/android/{en-US,es-ES}/`: título, descripción corta y larga, y changelogs por versionCode. Las imágenes (icono, banner de TV y capturas) solo están en `en-US`; F-Droid las usa también para el resto de idiomas.
- `docs/fdroid/io.github.hanryu27.openiptv.yml`: la receta que va en `metadata/` de [fdroiddata](https://gitlab.com/fdroid/fdroiddata). Pasa `fdroid lint`.
- `tools/build-ffmpeg.sh` descarga FFmpeg de un commit fijo. En F-Droid, ese commit llega como `srclib` (`FFmpeg@<commit>`) y la receta lo enlaza donde el script lo espera. Si se cambia el commit, hay que cambiarlo en los dos sitios.
- `tools/release.sh` vuelve a compilar FFmpeg y falla si el APK no la lleva: un APK sin ella no coincidiría con el de F-Droid.

Las capturas se hicieron en los emuladores (Pixel 10a y Google TV) con una lista de ejemplo con nombres y logos inventados; nunca con la lista real.

## Antes de enviar

1. El repositorio es público y la versión está publicada en GitHub Releases con su etiqueta `vX.Y.Z` (`tools/release.sh`).
2. Comprobar la receta con el servidor de compilación de F-Droid (imagen Docker `registry.gitlab.com/fdroid/fdroidserver:buildserver`): `fdroid build --verbose io.github.hanryu27.openiptv:<versionCode>` tiene que terminar y verificar el APK de `Binaries`.

## Enviar a F-Droid

1. Crear una cuenta en gitlab.com y hacer un fork de `fdroid/fdroiddata`.
2. En una rama nueva, copiar la receta a `metadata/io.github.hanryu27.openiptv.yml`.
3. Abrir la merge request con la plantilla «App inclusion». El CI de fdroiddata compila la app; los revisores pueden pedir cambios. Suele tardar de semanas a algún mes.
4. Las versiones siguientes se detectan solas por la etiqueta (`AutoUpdateMode` y `UpdateCheckMode`): basta con publicar con `tools/release.sh`.

## IzzyOnDroid: descartado

No se envía. Su política de inclusión rechaza las apps cuyo código está escrito en todo o en parte con herramientas de IA generativa, y buena parte del código de OpenIPTV lo está. Las peticiones van por issue en `codeberg.org/IzzyOnDroid/repodata` (su repositorio de GitLab está archivado), y el formulario pide declarar el uso de IA.
