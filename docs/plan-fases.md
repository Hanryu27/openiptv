# Plan por fases

Cada fase termina con una APK instalable, probada en un móvil y en el Chromecast con Google TV 4K, y con un PR revisado por Alejandro. No empieces una fase sin que la anterior esté fusionada.

Prioridad acordada: la TV antes que el coche. Android Auto va al final.

## F0: base del proyecto

Objetivo: un proyecto que compila, con CI y el parser M3U probado. Sin UI real.

- [x] Proyecto Gradle (Kotlin DSL, version catalog) con los módulos de `arquitectura.md`, aunque estén casi vacíos.
- [x] `applicationId` `io.github.hanryu27.openiptv`, minSdk 26.
- [x] Hilt configurado; `MainActivity` y `TvActivity` con una pantalla "Hola" cada una; manifiesto con `LAUNCHER`, `LEANBACK_LAUNCHER`, banner provisional y `uses-feature` de TV con `required="false"`.
- [x] ktlint y detekt.
- [x] GitHub Actions: `assembleDebug`, `test`, `lint` en cada PR.
- [x] Parser M3U en `:core:parser` con los 8 tests de `formatos.md` (REQ-NF-02).
- [x] README con cómo compilar e instalar en el Chromecast por `adb`.
- [x] Licencia: Apache-2.0 (`LICENSE` y `NOTICE`, D49).

Hecho cuando: CI en verde, la APK se instala en móvil y Chromecast y aparece en ambos lanzadores.

## F1: MVP móvil y reproducción

Requisitos: REQ-SRC-01 a 06 y 08, REQ-CH-01 a 06, REQ-PLAY-01 a 08.

Orden sugerido:

- [x] 1. Room + repositorios + importación de lista por URL y por fichero.
- [x] 2. `PlaybackService` con ExoPlayer y `MediaController`.
- [x] 3. Pantallas móviles: fuentes, grupos/canales, búsqueda, favoritos, recientes, reproductor.
- [x] 4. Segundo plano, PiP, modo solo audio, reconexión.
- [x] 5. Refresco periódico.

Pendiente de F1 (hecho en F4d, ver D15 en `decisiones.md`):

- [x] Extensión FFmpeg de Media3 como respaldo de audio AC3/E-AC3/MP2 (parte de REQ-PLAY-05; F4d). Mientras tanto se usan los decodificadores del dispositivo; el Chromecast con Google TV decodifica AC3 y E-AC3 por hardware.

Hecho cuando: Alejandro puede añadir su lista M3U por URL y por fichero, y ver y escuchar canales en el móvil.

## F2: Android TV

Requisitos: REQ-TV-01 a 06.

Reutiliza la capa común de F1; solo cambia la UI. Probar todo con el mando del Chromecast.

- [x] 0. Favoritos por canal exacto (`tvg-id` + nombre), con migración de Room v1→v2 (D19).
- [x] 1. Cola de zapping con ventana deslizante para listas de miles de canales.
- [x] 2. Base de TV: tema, panel lateral, Fuentes y editor con teclado en pantalla (REQ-TV-02, REQ-TV-05).
- [x] 3. Canales, favoritos y recientes con el mando (REQ-TV-02, REQ-TV-06).
- [x] 4. Reproductor de TV: zapping, lista superpuesta y banner de información (REQ-TV-03, REQ-TV-04).
- [x] 5. Banner del lanzador y comprobación de REQ-TV-01.

Probado en un emulador de Google TV (Android 14) con una lista de 20.000 canales y solo teclas del mando; el cambio de canal HLS tarda 1,1 a 1,5 s allí. Queda por comprobar en el Chromecast real: la fluidez con 20.000 canales, el cambio de canal en menos de 2 s, el arranque en frío (REQ-NF-03) y la comodidad del uso diario.

Hecho cuando: el uso diario es cómodo en el Chromecast solo con el mando.

## F3: Xtream Codes y EPG

Requisitos: REQ-SRC-07, REQ-XT-01, REQ-XT-04, REQ-EPG-01 a 07.

La guía y las cuentas Xtream usan la capa común; la TV y el móvil tienen su propia UI (la rejilla también en el móvil, a petición de Alejandro).

- [x] 1. Parser de la API de Xtream (`:core:parser`), tolerante con números como texto y `null`, con fixtures.
- [x] 2. Parser XMLTV en streaming (`.gz` por bytes mágicos, fechas en UTC, ventana de días).
- [x] 3. Room v3 con migración 2→3 (sin borrar nada) y contraseña de Xtream cifrada con el Keystore.
- [x] 4. Cuentas Xtream: alta validada con `player_api.php`, estado y caducidad, canales en directo por categoría y formato `m3u8`/`ts` (REQ-SRC-07, REQ-XT-01, REQ-XT-04).
- [x] 5. Importación de la guía (`url-tvg`, a mano o `xmltv.php`), emparejado con los canales y consultas «ahora / a continuación» (REQ-EPG-01 a 05, 07).
- [x] 6. Capa común: «ahora / a continuación» en las listas y el reproductor, estado de la guía y datos de la rejilla.
- [x] 7. UI móvil: editor de cuentas Xtream, estado de cuenta y guía, programa en lista y reproductor, rejilla (REQ-EPG-05).
- [x] 8. UI TV: lo mismo con el mando, banner con el programa actual y rejilla de guía (REQ-TV-04, REQ-EPG-06).

Probado en un emulador de Google TV (la UI móvil, lanzada también en él) con `tools/fake_xtream_server.py`, de 10.000 canales y unos 840.000 programas: la guía (≈220 MB de XML) se importa en unos 2 minutos con la memoria estable (≈140 MB de PSS) y la rejilla de un grupo de 2.500 canales responde con normalidad. Queda por comprobar en el Chromecast real con un proveedor de verdad: el tiempo de importación, la fluidez de la rejilla y el emparejado de tu guía.

Hecho cuando: una cuenta Xtream muestra canales con "ahora / a continuación" y la rejilla de guía funciona en TV.

## F4: ampliaciones

La fase se divide en cuatro subfases, cada una en su rama y su PR (cada rama parte de la anterior): primero lo barato y sin riesgo, y al final lo que solo se hace si hace falta.

### F4a: streams extra y copia de seguridad

Requisitos: REQ-NF-06, formatos de F4a en `formatos.md`.

- [x] 1. DASH (`.mpd`), RTSP y RTMP con los módulos de Media3, con tests del `MediaSource` de cada tipo.
- [x] 2. Copia de seguridad en JSON: fuentes, favoritos (en su orden), grupos ocultos y ajustes, sin las contraseñas de Xtream (D30). Importar añade a lo que ya hay sin duplicar.
- [x] 3. Exportar e importar desde Fuentes en móvil y TV (solo si el dispositivo tiene selector de ficheros), con aviso de que el fichero lleva las URLs de las listas.

Probado en el emulador de Google TV: DASH público, RTSP y RTMP con MediaMTX local (RTSP prueba UDP, recibe `461` y ExoPlayer pasa a TCP). La exportación y la importación se prueban con tests, porque el emulador no trae selector de ficheros.

Hecho cuando: los canales DASH, RTSP y RTMP se reproducen y una copia se restaura en un dispositivo limpio.

### F4b: películas y series de Xtream

Requisitos: REQ-XT-02, REQ-XT-03.

- [x] 1. Parsers de `get_vod_streams`, `get_vod_info`, `get_series` y `get_series_info`, tolerantes (episodios como objeto o como lista de listas), con fixtures.
- [x] 2. Catálogo bajo demanda (`XtreamCatalogRepository`): no se guarda en Room, se pide al abrir cada categoría o ficha y se recuerda 10 minutos en memoria.
- [x] 3. Reproducción de películas y episodios por el servicio: la UI envía un `mediaId` `vod:<tipo>:<fuente>:<id>:<extensión>` y el servicio construye la URL con la contraseña; barra de posición y saltos de ±10 s.
- [x] 4. Capa común: `CatalogViewModel` (cuenta, categoría, búsqueda), fichas de película y de serie y cola de episodios.
- [x] 5. UI móvil: pestaña «Cine» con rejilla de pósters, fichas y controles de película en el reproductor.
- [x] 6. UI TV: «Películas» y «Series» en el panel lateral, rejilla con foco, fichas, y en el reproductor izquierda/derecha saltan, OK pausa y arriba/abajo cambian de episodio.

- [x] 7. Vídeos a la carta dentro de listas M3U (D40): Cine muestra los grupos de una lista cuyas URLs son `/movie/` o `/series/`, y desde «Gestionar grupos» (móvil) se puede marcar cualquier otro grupo. Se reproducen como canales, sin ficha ni temporadas, y el reproductor ofrece los controles de película si el vídeo tiene duración. La pestaña se llama «VOD» y, en las series de una lista, los episodios `Serie S01 E01` se agrupan por serie, con ficha de temporadas y episodios (D41).

Probado en el emulador (UI móvil y de TV) con `tools/fake_xtream_server.py`, que ahora sirve un catálogo de prueba: categorías, fichas, temporadas y episodios, y reproducción de vídeos MP4 públicos por `/movie/` y `/series/`.

Hecho cuando: puedes explorar y ver películas y series de tu cuenta Xtream en móvil y en TV.

### F4c: catch-up

Requisitos: REQ-PLAY-09.

- [x] 1. Constructor de URLs de catch-up (`CatchupUrls`): tipos M3U `default`, `append`, `shift`, `flussonic` y `xc`, y el `timeshift` de Xtream; plantillas con `{utc}`, `${start}`, `{Y}{m}{d}{H}{M}{S}`... La cabecera `#EXTM3U` puede dar el `catchup`, los días y la plantilla por defecto.
- [x] 2. Datos y servicio: Room v4 (zona horaria del servidor Xtream, sin borrar nada), `CatchupRequest` y resolución de la URL en el servicio de reproducción, con la contraseña descifrada.
- [x] 3. Capa común: `GuideViewModel.playCatchup`.
- [x] 4. UI: en la rejilla de guía, un programa pasado (o en curso) de un canal con catch-up se ve desde el principio: en el móvil, desde el diálogo del programa; en la TV, con OK sobre un programa ya terminado (el panel inferior lo indica).

Probado en el emulador con `tools/fake_xtream_server.py` (los canales pares tienen archivo): la petición `/timeshift/` llega con los minutos y la hora de inicio en la zona del servidor.

Hecho cuando: un programa pasado de un canal con archivo se reproduce desde la guía.

### F4d: extensión FFmpeg

Requisitos: resto de REQ-PLAY-05 (D15). Ver `docs/ffmpeg.md`.

- [x] 1. Módulo `:decoder-ffmpeg` con el renderizador de Media3 y `tools/build-ffmpeg.sh`, que compila FFmpeg (LGPL, solo AC3, E-AC3 y MP2) para las cuatro arquitecturas. La compilación de la parte nativa es opcional: sin FFmpeg, la app se compila igual.
- [x] 2. Enganche al reproductor (`DefaultRenderersFactory` con extensiones como respaldo) y prueba de que se usa.
- [x] 3. Documentación del proceso y de las licencias.

Probado en el emulador de Google TV, que solo trae el decodificador de MP3: los streams con AC3, E-AC3 y MP2 suenan con la extensión (decodificadores `ffmpegLavc…-ac3`, `-eac3` y `-mp2`). Queda por comprobar en el Chromecast real si de verdad hace falta (normalmente decodifica AC3 y E-AC3 por hardware).

Hecho cuando: un canal con audio AC3, E-AC3 o MP2 suena en un dispositivo que no lo decodifica.

## F5: Android Auto (modo radio)

Requisitos: REQ-AUTO-01 a 06.

- [x] 1. Android Auto ve la app: `automotive_app_desc.xml` y su `meta-data`; `PlaybackService` exportado con la misma política de conexión (`ControllerPolicy`: la propia app y los controladores de confianza del sistema). REQ-AUTO-01.
- [x] 2. Árbol de navegación (`AutoLibrary`): raíz con Favoritos, Recientes y Grupos (de la fuente activa, sin ocultos ni VOD), listas de canales con logo, paginadas y con un tope de 500; el canal elegido se reproduce con su lista como cola. El coche se suscribe a las listas y se le avisa cuando cambian. REQ-AUTO-02, REQ-AUTO-06.
- [x] 3. Solo audio mientras haya un coche conectado (`CarAudioOnly`) y el programa actual de la guía en los metadatos. REQ-AUTO-03.
- [x] 4. "Pon <canal> en OpenIPTV": el canal en directo más parecido, con el resto de resultados como cola; sin canal, el último visto. Búsqueda también desde la pantalla del coche. REQ-AUTO-04.
- [x] 5. Aviso único en la pantalla del coche la primera vez que se reproduce con datos móviles. REQ-AUTO-05.

Probado con el Desktop Head Unit (DHU) contra el Pixel 2 XL: la app aparece en Auto; las tres pestañas, los grupos y los canales con logo; un canal en directo suena sin crear decodificador de vídeo; el programa actual aparece bajo el canal sin cortar la reproducción; al cambiar la fuente activa en el móvil, el coche actualiza los grupos solo; y al desconectar el coche el vídeo vuelve en el móvil. En el DHU los toques simulados no llegan a los botones de la pantalla de reproducción (pausa, siguiente, cola), así que esos botones, la voz y el aviso de datos móviles quedan por probar en el coche. Para la prueba hay que activar en Android Auto el modo desarrollador y "fuentes desconocidas" (la app no se distribuye por Google Play).

Hecho cuando: en el coche se navega por favoritos, recientes y grupos y se escucha un canal sin tocar el móvil.

## Publicación

Versiones SemVer y releases de GitHub firmadas con la clave del autor (D52, D53).

- [x] 1. versionName y versionCode en `app/build.gradle.kts`; la compilación comprueba que el versionCode sigue la fórmula de D53.
- [x] 2. Notas de versión en `fastlane/metadata/android/{en-US,es-ES}/changelogs/`.
- [x] 3. `tools/release.sh`: compila, comprueba la firma y los 16 KB y crea la etiqueta y un borrador de release.
- [ ] 4. Publicar la 0.1.0, con la guía apagada (D56).
- [ ] 5. Averiguar por qué la guía no carga con la lista real y volver a activarla (`Features.EPG`).

## Publicación en F-Droid (opcional)

Ver `docs/fdroid.md`. F-Droid publicará el APK firmado por el autor, verificado con su propia compilación.

- [x] Build reproducible desde cualquier carpeta, con FFmpeg (D55, D58).
- [x] FFmpeg en un commit fijo; `tools/release.sh` la compila y comprueba que va en el APK.
- [x] Metadatos de `fastlane/` (textos en inglés y español, icono, banner y capturas de móvil y TV).
- [x] Receta para fdroiddata (`docs/fdroid/`), que pasa `fdroid lint`.
- [x] Hacer público el repositorio y publicar la 0.1.0.
- [x] Compilar la receta con el servidor de compilación de F-Droid (imagen de la CI de fdroiddata; el APK coincide con el firmado).
- [x] Enviar la merge request a fdroiddata (!60226, abierta el 2026-12-02). Espera al 22 de enero de 2027 (3 meses de desarrollo) y a la 0.1.1, que corrige `checkupdates`.
- IzzyOnDroid descartado: no admite código escrito con IA (ver `docs/fdroid.md`).
