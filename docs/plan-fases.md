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
- [x] Licencia: pendiente (ver `decisiones.md`); no añadir fichero de licencia hasta decidirla.

Hecho cuando: CI en verde, la APK se instala en móvil y Chromecast y aparece en ambos lanzadores.

## F1: MVP móvil y reproducción

Requisitos: REQ-SRC-01 a 06 y 08, REQ-CH-01 a 06, REQ-PLAY-01 a 08.

Orden sugerido:

- [x] 1. Room + repositorios + importación de lista por URL y por fichero.
- [x] 2. `PlaybackService` con ExoPlayer y `MediaController`.
- [x] 3. Pantallas móviles: fuentes, grupos/canales, búsqueda, favoritos, recientes, reproductor.
- [x] 4. Segundo plano, PiP, modo solo audio, reconexión.
- [x] 5. Refresco periódico.

Pendiente de F1 (aplazado a F4, ver D15 en `decisiones.md`):

- [ ] Extensión FFmpeg de Media3 como respaldo de audio AC3/E-AC3/MP2 (parte de REQ-PLAY-05). Mientras tanto se usan los decodificadores del dispositivo; el Chromecast con Google TV decodifica AC3 y E-AC3 por hardware.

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

Hecho cuando: una cuenta Xtream muestra canales con "ahora / a continuación" y la rejilla de guía funciona en TV.

## F4: ampliaciones

Requisitos: REQ-XT-02, REQ-XT-03, REQ-PLAY-09, REQ-NF-06, extensión FFmpeg (resto de REQ-PLAY-05), formatos de F4 en `formatos.md`. Se priorizan según uso real.

## F5: Android Auto (modo radio)

Requisitos: REQ-AUTO-01 a 06.

Probar primero con el Desktop Head Unit (DHU) y luego en el coche, activando "fuentes desconocidas" en los ajustes de desarrollador de Android Auto (la app no se distribuye por Google Play).

## Publicación en F-Droid (opcional)

Cuando el repositorio pase a público: build reproducible, metadatos de F-Droid (`fastlane/metadata/android/`), revisar que no haya dependencias no libres.
