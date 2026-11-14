# :rtmp-client

Cliente RTMP que usa `media3-datasource-rtmp` (`io.antmedia.rtmp_client.RtmpClient` y su librería nativa
`librtmp-jni.so`), compilado aquí en lugar de usar `io.antmedia:rtmp-client:3.2.0` de Maven Central (decisión D48).

## Por qué

La `librtmp-jni.so` de la 3.2.0 (2021) está enlazada con páginas de 4 KB. En dispositivos con páginas de 16 KB
(Android 15+) no se puede cargar, y Android 16+ abre la app en modo de compatibilidad con un aviso. El proyecto original
lo arregló en 2025 con una opción del enlazador, pero no ha publicado versión nueva, y Media3 sigue pidiendo la 3.2.0.

## Origen

- Proyecto: <https://github.com/ant-media/LibRtmp-Client-for-Android>, commit
  `3af67842f517f9c6bbd22b961878624d0c44b713` (2025-09-03).
- `src/main/java` y `src/main/cpp` se copian **sin cambios**. Entre la 3.2.0 y ese commit no cambia ningún fichero de
  código: solo el `CMakeLists.txt` y el `build.gradle` del original.
- De `librtmp/` se dejan fuera los ficheros que no hacen falta para compilar (`Makefile`, `librtmp.3`,
  `librtmp.3.html`, `librtmp.pc.in`).
- `CMakeLists.txt`, `build.gradle.kts` y `AndroidManifest.xml` son nuestros. Compilan las mismas fuentes con las mismas
  opciones (`NO_CRYPTO`: sin RTMPS ni RTMPE), enlazan con `-z max-page-size=16384` y dejan como aviso un `memcpy` sin
  declarar que el Clang del NDK r26 rechaza.

## Licencias

- Envoltorio JNI y clases Java: Apache-2.0 (`LICENSE`).
- librtmp: LGPL-2.1 (`src/main/cpp/librtmp/COPYING`). Se enlaza en una librería dinámica propia, como en la versión de
  Maven, así que se puede sustituir por otra.

## Cuándo quitarlo

Si sale en Maven Central una versión de `io.antmedia:rtmp-client` alineada a 16 KB (o Media3 cambia de cliente), basta
con borrar este módulo, quitar el `exclude` de `core/playback/build.gradle.kts` y comprobar el APK con
`tools/check-16kb.sh`.
