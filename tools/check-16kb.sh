#!/bin/bash
# Comprueba que todas las librerías nativas de un APK se pueden cargar en dispositivos con páginas de 16 KB
# (Android 15+): cada segmento LOAD del ELF debe estar alineado a 16 KB o más. La alineación dentro del ZIP la
# garantiza AGP; esto mira la de las propias librerías, que depende de cómo se enlazaron.
#
# Uso: tools/check-16kb.sh app/build/outputs/apk/release/app-release-unsigned.apk [más APKs...]
# Usa `readelf` (binutils) o, si no está, el `llvm-readelf` del NDK.
set -eu

READELF="$(command -v readelf || true)"
if [[ -z "$READELF" ]]; then
    SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
    READELF="$(find "$SDK/ndk" -path '*/prebuilt/*/bin/llvm-readelf' 2>/dev/null | head -1)"
fi
[[ -n "$READELF" ]] || { echo "No encuentro readelf ni llvm-readelf" >&2; exit 2; }

status=0
for apk in "$@"; do
    tmp="$(mktemp -d)"
    unzip -q "$apk" 'lib/*' -d "$tmp" 2>/dev/null || true
    while IFS= read -r so; do
        min=""
        for align in $("$READELF" -lW "$so" | awk '$1 == "LOAD" { print $NF }'); do
            if [[ -z "$min" ]] || (( align < min )); then min=$((align)); fi
        done
        if [[ -z "$min" ]] || (( min < 16384 )); then
            echo "NO   ${so#"$tmp"/} ($apk): LOAD alineado a ${min:-?} bytes"
            status=1
        else
            echo "OK   ${so#"$tmp"/}"
        fi
    done < <(find "$tmp/lib" -name '*.so' 2>/dev/null | sort)
    rm -rf "$tmp"
done
exit $status
