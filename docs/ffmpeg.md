# Extensión FFmpeg (F4d)

Respaldo de audio para **AC3, E-AC3 y MP2** (REQ-PLAY-05): cuando el decodificador del dispositivo no existe, el reproductor usa `FfmpegAudioRenderer`, la extensión de Media3, con una FFmpeg compilada solo con esos tres decodificadores. Con `EXTENSION_RENDERER_MODE_ON` va detrás de los decodificadores del dispositivo, así que solo se usa si hace falta (D15).

## Qué hay en el repositorio

- `:decoder-ffmpeg`: las clases Java y el código JNI del módulo `decoder_ffmpeg` de Media3 1.11.1 (Apache 2.0, con su cabecera), copiados porque Media3 no lo publica en Maven. **Un solo cambio** respecto al original, anotado en `FfmpegLibrary.java`: la capa II de MPEG (MP2) se decodifica con el decodificador `mp2` de FFmpeg; el original la mandaba al `mp3`, que solo entiende la capa III y no la abría.
- `tools/build-ffmpeg.sh`: descarga FFmpeg 6.0 (un commit fijo de la rama `release/6.0`) y la compila para `armeabi-v7a`, `arm64-v8a`, `x86` y `x86_64`.
- La librería compilada **no** se sube al repositorio (`decoder-ffmpeg/src/main/jni/ffmpeg/` está en `.gitignore`).

## Compilarla

Hace falta un PC Linux x86_64 con `git` y `make`, el NDK r26 y CMake 3.22:

```bash
sdkmanager "ndk;26.3.11579264" "cmake;3.22.1"
tools/build-ffmpeg.sh        # unos minutos
./gradlew assembleDebug      # el APK incluye libffmpegJNI.so (≈3 MB por arquitectura)
```

Variables opcionales de `tools/build-ffmpeg.sh`: `NDK_PATH`, `FFMPEG_COMMIT` y `DECODERS` (por defecto `ac3 eac3 mp2`; Media3 admite más, ver su página de formatos). El módulo solo compila la parte nativa si existe `android-libs/`; sin ella, la app se compila igual (también el CI) y el renderizador queda desactivado: solo se usan los decodificadores del dispositivo.

## Comprobarlo

En el emulador de Google TV (que solo trae el decodificador de MP3) se reprodujeron streams MPEG-TS con audio AC3, E-AC3 y MP2 generados con `ffmpeg`; el decodificador de audio elegido fue `ffmpegLavc60.3.100-ac3`, `-eac3` y `-mp2`. Sin la extensión, esos canales se ven pero no suenan. `FfmpegRendererTest` comprueba que `DefaultRenderersFactory` añade el renderizador detrás del del dispositivo.

## Licencias

- El código de Media3 es Apache 2.0.
- FFmpeg se compila **sin** `--enable-gpl` ni `--enable-nonfree`, solo con decodificadores LGPL 2.1+. Se enlaza de forma **estática** en `libffmpegJNI.so`: para cumplir la LGPL quien reciba un APK debe poder volver a enlazarlo con otra FFmpeg, y para eso basta el código y los scripts de este repositorio (`tools/build-ffmpeg.sh`). Si el repositorio se hace público y se publica un APK, hay que adjuntar la nota de licencia de FFmpeg y la forma de obtener su código fuente.
- El proyecto es Apache-2.0 (D49), compatible con una FFmpeg LGPL en uso así. `NOTICE` lista FFmpeg entre el código de terceros.
- F-Droid construye desde el código fuente: tendrá que compilar FFmpeg en su servidor de compilación (o publicarse la variante sin la extensión). Está por ver al preparar la publicación.
