# librtmp-jni: el mismo código que io.antmedia:rtmp-client 3.2.0 (ver README.md), compilado aquí para que la librería
# se pueda cargar en dispositivos con páginas de memoria de 16 KB (Android 15+).
cmake_minimum_required(VERSION 3.22.1)
project(rtmp-jni C)

add_library(rtmp-jni SHARED
        src/main/cpp/librtmp-jni.c
        src/main/cpp/rtmpmuxer.c
        src/main/cpp/flvmuxer/xiecc_rtmp.c
        src/main/cpp/librtmp/amf.c
        src/main/cpp/librtmp/hashswf.c
        src/main/cpp/librtmp/log.c
        src/main/cpp/librtmp/parseurl.c
        src/main/cpp/librtmp/rtmp.c)

target_include_directories(rtmp-jni PRIVATE src/main/cpp/librtmp)
# Sin OpenSSL, como el original: RTMPS y RTMPE no están disponibles.
target_compile_definitions(rtmp-jni PRIVATE NO_CRYPTO)
# Código C de 2016: el Clang del NDK r26 rechaza un `memcpy` sin `#include <string.h>` en flvmuxer (la parte de
# publicar streams, que Media3 no usa). Clang conoce su firma, así que basta con dejarlo en aviso; el código no se toca.
target_compile_options(rtmp-jni PRIVATE -Wno-error=implicit-function-declaration)
# Sin build ID: el enlazador lo calcula antes de quitar la información de depuración, que lleva la ruta de la
# carpeta de compilación, y cambiaría entre compilaciones del mismo código (D58).
target_link_options(rtmp-jni PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--build-id=none")
target_link_libraries(rtmp-jni log)
