#!/bin/bash
# Compila FFmpeg (solo los decodificadores AC3, E-AC3 y MP2, LGPL) para el módulo opcional :decoder-ffmpeg (F4d).
#
# Requisitos: NDK r26 (`sdkmanager "ndk;26.3.11579264" "cmake;3.22.1"`), git, make y un PC Linux x86_64.
# Uso:        tools/build-ffmpeg.sh            y después        ./gradlew assembleDebug
# Variables:  NDK_PATH, HOST_PLATFORM, FFMPEG_COMMIT, DECODERS (separados por espacios).
# Resultado:  decoder-ffmpeg/src/main/jni/ffmpeg/android-libs/<abi>/*.a (ignorado por git).
set -eu

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODULE="$ROOT/decoder-ffmpeg/src/main"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
NDK_PATH="${NDK_PATH:-$SDK/ndk/26.3.11579264}"
HOST_PLATFORM="${HOST_PLATFORM:-linux-x86_64}"
# Commit fijo de la rama release/6.0: el mismo código en cada compilación, para que el APK sea reproducible (D58).
FFMPEG_COMMIT="${FFMPEG_COMMIT:-573f2b81ebd97da81def2ba762e81b0328547004}"
MIN_SDK=26 # igual que el minSdk de la app
read -r -a DECODERS <<< "${DECODERS:-ac3 eac3 mp2}"

FFMPEG_DIR="$MODULE/jni/ffmpeg"
if [[ ! -d "$FFMPEG_DIR" ]]; then
    git init -q "$FFMPEG_DIR"
    git -C "$FFMPEG_DIR" fetch -q --depth=1 https://github.com/FFmpeg/FFmpeg.git "$FFMPEG_COMMIT"
    git -C "$FFMPEG_DIR" checkout -q FETCH_HEAD
fi
# Una copia ya descargada (o la de F-Droid) tiene que ser la del commit fijado.
actual="$(git -C "$FFMPEG_DIR" rev-parse HEAD)"
if [[ "$actual" != "$FFMPEG_COMMIT" ]]; then
    echo "FFmpeg en $FFMPEG_DIR está en $actual, no en $FFMPEG_COMMIT. Bórrala y vuelve a ejecutar el script." >&2
    exit 1
fi
cd "$MODULE/jni"
./build_ffmpeg.sh "$MODULE" "$NDK_PATH" "$HOST_PLATFORM" "$MIN_SDK" "${DECODERS[@]}"
