#!/bin/bash
# Compila FFmpeg (solo los decodificadores AC3, E-AC3 y MP2, LGPL) para el módulo opcional :decoder-ffmpeg (F4d).
#
# Requisitos: NDK r26 (`sdkmanager "ndk;26.3.11579264" "cmake;3.22.1"`), git, make y un PC Linux x86_64.
# Uso:        tools/build-ffmpeg.sh            y después        ./gradlew assembleDebug
# Variables:  NDK_PATH, HOST_PLATFORM, FFMPEG_BRANCH, DECODERS (separados por espacios).
# Resultado:  decoder-ffmpeg/src/main/jni/ffmpeg/android-libs/<abi>/*.a (ignorado por git).
set -eu

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODULE="$ROOT/decoder-ffmpeg/src/main"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
NDK_PATH="${NDK_PATH:-$SDK/ndk/26.3.11579264}"
HOST_PLATFORM="${HOST_PLATFORM:-linux-x86_64}"
FFMPEG_BRANCH="${FFMPEG_BRANCH:-release/6.0}"
MIN_SDK=26 # igual que el minSdk de la app
read -r -a DECODERS <<< "${DECODERS:-ac3 eac3 mp2}"

if [[ ! -d "$MODULE/jni/ffmpeg" ]]; then
    git clone --depth=1 --branch="$FFMPEG_BRANCH" https://github.com/FFmpeg/FFmpeg.git "$MODULE/jni/ffmpeg"
fi
cd "$MODULE/jni"
./build_ffmpeg.sh "$MODULE" "$NDK_PATH" "$HOST_PLATFORM" "$MIN_SDK" "${DECODERS[@]}"
