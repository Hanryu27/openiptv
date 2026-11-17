# OpenIPTV

[English](README.md) · **Español**

Reproductor IPTV nativo para Android (móvil y Android TV). La app **no incluye contenido**: cada usuario aporta sus propias listas.

Estado: **F5** (Android Auto, modo radio) sobre **F4d** (extensión FFmpeg opcional para AC3, E-AC3 y MP2) sobre **F4c** (catch-up) sobre **F4b** (películas y series de Xtream) sobre **F4a** (streams DASH, RTSP y RTMP además de HLS y MPEG-TS, y copia de seguridad), sobre **F3** (Xtream Codes y guía de programación). El móvil permite añadir listas M3U y cuentas Xtream, navegar, buscar, favoritos y recientes, ver y escuchar canales y consultar la guía (programa actual y siguiente en las listas y rejilla de programación); la TV hace lo mismo solo con el mando (panel lateral, lista de canales, zapping con arriba/abajo, lista superpuesta con OK, banner con el programa actual y rejilla de guía). Consulta `docs/` para requisitos, arquitectura y plan por fases.

**La versión 0.1.0 sale con la guía de programación apagada**: la pestaña Guía, el programa actual y siguiente en las listas y el catch-up (que se elige desde la guía). Todavía no carga bien con listas reales y volverá en una versión posterior (D56). Los pasos marcados *(apagado en la 0.1.0)* no se aplican por ahora.

## Descarga

El APK firmado de cada versión está en [GitHub Releases](https://github.com/Hanryu27/openiptv/releases), con su SHA-256. Para comprobar que un APK es auténtico, `apksigner verify --print-certs openiptv-<versión>.apk` (en las `build-tools` del SDK de Android) debe mostrar esta huella SHA-256 del certificado:

```
13ac1a1258637c8a8a3c80803bb824ee4f5b73fec58f3ef9ea50b459f1916d45
```

Un APK publicado no se puede instalar encima de una build de desarrollo (ni al revés) porque están firmados con claves distintas: Android pide desinstalar antes, y eso borra los datos de la app. Exporta una copia de seguridad antes de cambiar.

## Uso rápido (móvil)

1. **Fuentes → Añadir fuente**: desde una URL (opcionalmente con User-Agent, Referer e intervalo de actualización automática) o desde un fichero local.
2. En **Canales** aparecen los grupos de la lista; toca un canal para reproducirlo. Con anterior/siguiente haces zapping dentro del grupo.
3. **Cuenta Xtream Codes**: en Fuentes → Añadir fuente → Cuenta Xtream Codes, con servidor (`http://host:puerto`), usuario y contraseña. La contraseña se guarda cifrada; se muestran el estado y la caducidad. El formato (HLS o MPEG-TS) se elige en el editor.
4. **Guía** *(apagado en la 0.1.0)*: las listas con `url-tvg` y las cuentas Xtream importan su guía XMLTV en segundo plano; también puedes escribir su URL a mano en el editor, y «Actualizar guía» (menú de la fuente) la vuelve a importar. La pestaña **Guía** muestra la rejilla de favoritos o de un grupo.
5. **Copia de seguridad**: en Fuentes, «Exportar copia de seguridad» y «Importar copia de seguridad» guardan y restauran tus fuentes, favoritos y ajustes en un JSON (sin las contraseñas de Xtream; el fichero lleva las URLs de tus listas, guárdalo en un sitio de confianza).
6. **Películas y series**: con una cuenta Xtream, la pestaña **VOD** (en la TV, «Películas» y «Series» del panel lateral) muestra su catálogo por categorías, con ficha, sinopsis y reproducción; los episodios de una serie quedan en cola. El catálogo se pide al servidor al abrir cada categoría.
7. **Catch-up** *(apagado en la 0.1.0)*: en la guía, un programa pasado de un canal con archivo (`catchup` en la lista o `tv_archive` en Xtream) se ve desde el principio: en el móvil, tocándolo y eligiendo «Ver desde el principio»; en la TV, con OK sobre un programa ya terminado. Solo llega hasta donde llega la guía (un día atrás).
8. **Android Auto**: la app aparece como app multimedia. En el coche hay Favoritos, Recientes y Grupos (de la fuente elegida en el móvil, sin películas ni series), y se escucha solo el sonido del canal con el programa actual. "Pon <canal> en OpenIPTV" reproduce el canal más parecido. La primera vez con datos móviles avisa de que también se descarga el vídeo. Como la app no está en Google Play, activa en Android Auto el modo desarrollador y "fuentes desconocidas".
9. En el reproductor: pistas de audio y subtítulos, favorito, **solo audio** (el vídeo se sigue descargando) e imagen en imagen. Al pulsar Inicio, el vídeo pasa a imagen en imagen y el audio sigue sonando en segundo plano con notificación.

En Android 17 o posterior, una fuente de tu red local (un NAS, Tvheadend, un servidor en `192.168.x.x`...) necesita el permiso de red local, que Android llama *Dispositivos cercanos*: la app lo pide al guardar esa fuente. Si lo deniegas, puedes darlo después en los permisos de la app.

La app no incluye contenido: cada usuario aporta sus listas. Las URLs de las listas pueden contener credenciales; la app no las muestra enteras ni las escribe en logs.

**Acerca de** (móvil: menú ⋮ de Fuentes; TV: último elemento del panel lateral) muestra la versión, el enlace al código fuente, la licencia y todas las librerías de código abierto que usa la app con su licencia.

## Requisitos de desarrollo

- JDK 17 (el build usa toolchain 17; con otro JDK, Gradle solo lo necesita para arrancar).
- Android SDK con la plataforma `android-37.0` (compileSdk 37). Indica su ruta con `ANDROID_HOME` o con `sdk.dir` en `local.properties` (no se sube al repositorio).
- NDK `26.3.11579264` y CMake `3.22.1`: el módulo `:rtmp-client` compila código C (D48). Si no están instalados, Gradle los descarga la primera vez si has aceptado las licencias del SDK (`sdkmanager --licenses`).
- No hace falta instalar Gradle: usa el wrapper (`./gradlew`).
- Los tests de datos usan Robolectric, que descarga la imagen de Android que necesita la primera vez (hace falta red).

## Compilar y probar

```bash
./gradlew assembleDebug                  # APK en app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease                # APK sin firmar con R8 (el CI también la compila)
./gradlew test                           # tests JVM
./gradlew lint ktlintCheck detekt        # análisis estático
./gradlew ktlintFormat                   # corrige el formato automáticamente
tools/check-16kb.sh app/build/outputs/apk/release/app-release-unsigned.apk  # librerías nativas a 16 KB
```

Antes de dar algo por terminado: `./gradlew assembleDebug test lint ktlintCheck detekt`. El mismo comando se ejecuta en GitHub Actions en cada pull request.

## Uso rápido (TV)

1. En **Fuentes**, pulsa OK en «Añadir fuente» → «Desde una URL» y rellena cada campo con OK (se abre el teclado en pantalla; «Hecho» confirma).
2. En **Canales**, el grupo enfocado muestra sus canales a la derecha. OK reproduce; con la flecha derecha llegas a la estrella de favorito.
3. **Guía** *(apagado en la 0.1.0)*: en la rejilla, izquierda/derecha recorren los programas de un canal, arriba/abajo cambian de canal y OK lo reproduce; el panel inferior detalla el programa. Una cuenta Xtream se añade en Fuentes → «Cuenta Xtream Codes».
4. En el reproductor: **arriba** canal siguiente, **abajo** canal anterior, **OK** lista de canales, **Atrás** cierra la lista o sale.

## Probar en un emulador de Google TV

```bash
sdkmanager "system-images;android-34;google-tv;x86"
avdmanager create avd -n GoogleTV_34 -k "system-images;android-34;google-tv;x86" -d tv_1080p
emulator -avd GoogleTV_34 -no-window -no-audio -gpu swiftshader_indirect   # o sin -no-window para verlo
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_DPAD_CENTER   # el mando se simula con keyevents
```

Desde el emulador, el PC es `10.0.2.2` (p. ej. `python3 -m http.server` en el PC y la URL `http://10.0.2.2:8000/lista.m3u`).

Para probar Xtream y la guía sin una cuenta real: `python3 tools/fake_xtream_server.py 8780 400` levanta un servidor con la cuenta ficticia `demo` / `demo-pass`, 400 canales (las pruebas de rendimiento usan 10000) y una guía XMLTV generada al arrancar; en la app, servidor `http://10.0.2.2:8780`. Los canales reproducen streams HLS públicos de prueba (los tres primeros devuelven 404 a propósito).

## Audio AC3, E-AC3 y MP2 (opcional)

Si tu dispositivo no decodifica esos formatos, compila la extensión FFmpeg antes de generar el APK (`tools/build-ffmpeg.sh`, ver `docs/ffmpeg.md`). Sin ella la app funciona igual con los decodificadores del dispositivo.

## Informes de fallos

Si la app se cierra de forma inesperada, en ese momento aparece un aviso que pregunta si quieres informar del fallo. Si aceptas, se abre en el navegador una incidencia nueva de este repositorio en GitHub con el informe ya escrito, y tú decides si la publicas (hace falta una cuenta de GitHub). El informe solo lleva la versión, el modelo, Android, el error y tu comentario, sin URLs ni credenciales. La incidencia es pública. No hay servidor y nada se envía sin tu permiso (D46).

Está activo en las builds release. En las de desarrollo no, para no abrir incidencias al probar; para activarlo, añade `openiptv.crashReports=true` a `local.properties` o compila con `-Popeniptv.crashReports=true`.

## Instalar en el móvil

Con la depuración USB activada:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Instalar en el Chromecast con Google TV por `adb`

1. En el Chromecast: **Ajustes → Sistema → Acerca de** y pulsa varias veces **Compilación del SO Android TV** (o "Build") hasta que diga que eres desarrollador.
2. **Ajustes → Sistema → Opciones para desarrolladores** y activa **Depuración por USB** (en Google TV esta opción también habilita la depuración por red).
3. Averigua la IP del Chromecast: **Ajustes → Red e Internet** → tu red Wi-Fi. El PC y el Chromecast deben estar en la misma red.
4. Desde el PC (`adb` viene en `platform-tools` del Android SDK):

   ```bash
   adb connect <IP_DEL_CHROMECAST>:5555
   ```

   La primera vez, el Chromecast pide aceptar la huella RSA del PC: marca "Permitir siempre" y acepta.
5. Instala la APK:

   ```bash
   adb -s <IP_DEL_CHROMECAST>:5555 install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   (`-s` solo hace falta si hay más de un dispositivo conectado; `adb devices` los lista.)
6. La app aparece en **Apps** de la pantalla de inicio con el banner provisional. Para abrirla desde el PC:

   ```bash
   adb -s <IP_DEL_CHROMECAST>:5555 shell am start -n io.github.hanryu27.openiptv/.TvActivity
   ```

Para desinstalar: `adb uninstall io.github.hanryu27.openiptv`. Para terminar la sesión: `adb disconnect <IP_DEL_CHROMECAST>:5555`.

Si `adb connect` da "connection refused", comprueba que la depuración USB sigue activada (se desactiva si reinicias en algunos modelos) y que la IP no ha cambiado.

## Módulos

`:app` · `:feature:mobile` · `:feature:tv` · `:core:ui` · `:core:presentation` · `:core:domain` · `:core:playback` · `:core:data` · `:core:parser` · `:core:model` · `:decoder-ffmpeg` · `:rtmp-client`. Ver `docs/arquitectura.md`.

## Licencia

Apache License 2.0: ver `LICENSE` y, para el código de terceros incluido (Media3, el cliente RTMP, librtmp y FFmpeg), `NOTICE`. librtmp y FFmpeg son LGPL 2.1 (`docs/ffmpeg.md`, `rtmp-client/README.md`). Decisión D49.
