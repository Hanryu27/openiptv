# OpenIPTV

Reproductor IPTV nativo para Android (móvil y Android TV). La app **no incluye contenido**: cada usuario aporta sus propias listas.

Estado: **F0** (base del proyecto). Compila, tiene el parser M3U probado y dos pantallas "Hola" (móvil y TV); todavía no reproduce nada. Consulta `docs/` para requisitos, arquitectura y plan por fases.

## Requisitos de desarrollo

- JDK 17 (el build usa toolchain 17; con otro JDK, Gradle solo lo necesita para arrancar).
- Android SDK con la plataforma `android-37.0` (compileSdk 37). Indica su ruta con `ANDROID_HOME` o con `sdk.dir` en `local.properties` (no se sube al repositorio).
- No hace falta instalar Gradle: usa el wrapper (`./gradlew`).

## Compilar y probar

```bash
./gradlew assembleDebug                  # APK en app/build/outputs/apk/debug/app-debug.apk
./gradlew test                           # tests JVM (parser M3U)
./gradlew lint ktlintCheck detekt        # análisis estático
./gradlew ktlintFormat                   # corrige el formato automáticamente
```

Antes de dar algo por terminado: `./gradlew assembleDebug test lint ktlintCheck detekt`. El mismo comando se ejecuta en GitHub Actions en cada pull request.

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

`:app` · `:feature:mobile` · `:feature:tv` · `:core:ui` · `:core:domain` · `:core:playback` · `:core:data` · `:core:parser` · `:core:model`. Ver `docs/arquitectura.md`.

## Licencia

Pendiente de decidir (ver `docs/decisiones.md`, P3). Hasta entonces no se concede ninguna licencia de uso.
