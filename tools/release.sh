#!/bin/bash
# Publica una versión (D53): compila el APK release firmado, lo comprueba y crea la etiqueta `vX.Y.Z` y un borrador
# de release en GitHub con el APK y su SHA-256. El borrador se revisa y se publica a mano en GitHub.
#
# Antes: subir `versionName` y `versionCode` en `app/build.gradle.kts`, escribir
# `fastlane/metadata/android/{en-US,es-ES}/changelogs/<versionCode>.txt` y fusionarlo en `main`.
# La firma usa las propiedades `openiptv.signing.*` de `~/.gradle/gradle.properties` (D52); este script no las lee.
#
# Uso: tools/release.sh [--dry-run]   (--dry-run se para antes de crear la etiqueta y la release)
# Necesita: git, gh (con sesión iniciada), JDK 17, las build-tools y el NDK r26 del SDK de Android, y make.
set -euo pipefail

REPO="Hanryu27/openiptv"
REPO_URL="https://github.com/$REPO.git"
# Huella SHA-256 del certificado de la clave de publicación. No es secreta: sirve para verificar el APK.
CERT_SHA256="13ac1a1258637c8a8a3c80803bb824ee4f5b73fec58f3ef9ea50b459f1916d45"
APK="app/build/outputs/apk/release/app-release.apk"

DRY_RUN=false
[[ "${1:-}" == "--dry-run" ]] && DRY_RUN=true

cd "$(dirname "$0")/.."
fail() { echo "ERROR: $*" >&2; exit 1; }
step() { echo; echo "==> $*"; }
# git contra GitHub por HTTPS con las credenciales de gh (el remoto puede ser SSH sin clave).
git_gh() { git -c credential.helper= -c credential.helper='!gh auth git-credential' "$@"; }

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BUILD_TOOLS="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -1)"
[[ -x "$BUILD_TOOLS/aapt2" && -x "$BUILD_TOOLS/apksigner" ]] || fail "No encuentro aapt2 y apksigner en $SDK/build-tools"
command -v gh > /dev/null || fail "Falta gh"

step "Comprobando el repositorio"
[[ -z "$(git status --porcelain)" ]] || fail "Hay cambios sin confirmar"
[[ "$(git rev-parse --abbrev-ref HEAD)" == "main" ]] || fail "La release se hace desde main"
git_gh fetch --quiet "$REPO_URL" main
[[ "$(git rev-parse HEAD)" == "$(git rev-parse FETCH_HEAD)" ]] || fail "main no coincide con main de GitHub"

# FFmpeg se vuelve a compilar desde el commit fijado: el APK publicado tiene que coincidir byte a byte con el que
# compila F-Droid (D58), y una copia antigua o sin FFmpeg daría otro APK.
step "Compilando FFmpeg"
tools/build-ffmpeg.sh

step "Compilando y pasando tests y análisis"
rm -rf ./*/build/intermediates/lint* ./*/*/build/intermediates/lint*
./gradlew assembleRelease test lint ktlintCheck detekt --no-build-cache --console=plain
[[ -f "$APK" ]] || fail "No hay APK firmado ($APK): faltan las propiedades openiptv.signing.*"
# El listado va a una variable: con pipefail, `grep -q` cortaría la salida de unzip y haría fallar la comprobación.
listing="$(unzip -l "$APK")"
grep -q "lib/arm64-v8a/libffmpegJNI.so" <<< "$listing" || fail "El APK no lleva la extensión FFmpeg"

step "Leyendo la versión"
# Sin `| head`: con pipefail, cortar la salida de aapt2 hace fallar el script (SIGPIPE).
badging="$("$BUILD_TOOLS/aapt2" dump badging "$APK")"
badging="${badging%%$'\n'*}"
VERSION_NAME="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<< "$badging")"
VERSION_CODE="$(sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" <<< "$badging")"
TAG="v$VERSION_NAME"
echo "$VERSION_NAME ($VERSION_CODE)"
NOTES_FILE="fastlane/metadata/android/en-US/changelogs/$VERSION_CODE.txt"
[[ -f "$NOTES_FILE" ]] || fail "Falta $NOTES_FILE"
[[ -f "fastlane/metadata/android/es-ES/changelogs/$VERSION_CODE.txt" ]] || fail "Falta el changelog en es-ES"
git rev-parse -q --verify "refs/tags/$TAG" > /dev/null && fail "La etiqueta $TAG ya existe en local"
[[ -z "$(git_gh ls-remote --tags "$REPO_URL" "refs/tags/$TAG")" ]] || fail "La etiqueta $TAG ya existe en GitHub"

step "Comprobando la firma"
"$BUILD_TOOLS/apksigner" verify --print-certs "$APK" > /dev/null || fail "La firma no es válida"
cert="$("$BUILD_TOOLS/apksigner" verify --print-certs "$APK" | sed -n '0,/certificate SHA-256 digest: /s/.*certificate SHA-256 digest: //p')"
[[ "$cert" == "$CERT_SHA256" ]] || fail "El APK no está firmado con la clave de publicación (SHA-256 $cert)"
echo "Certificado $cert"

step "Comprobando la alineación a 16 KB"
tools/check-16kb.sh "$APK"

step "Preparando dist/"
NAME="openiptv-$VERSION_NAME.apk"
mkdir -p dist
cp "$APK" "dist/$NAME"
(cd dist && sha256sum "$NAME" > "$NAME.sha256")
cat "dist/$NAME.sha256"

NOTES="$(mktemp)"
trap 'rm -f "$NOTES"' EXIT
{
    cat "$NOTES_FILE"
    echo
    echo "## Verify the APK"
    echo
    echo "SHA-256 of the signing certificate (\`apksigner verify --print-certs $NAME\`):"
    echo
    echo "\`$CERT_SHA256\`"
} > "$NOTES"

if $DRY_RUN; then
    echo
    echo "--dry-run: no se crea la etiqueta $TAG ni la release. APK en dist/$NAME."
    exit 0
fi

echo
echo "Se va a crear la etiqueta $TAG en $(git rev-parse --short HEAD), subirla a GitHub y abrir un borrador de release"
echo "con dist/$NAME y su SHA-256."
read -r -p "¿Continuar? [s/N] " answer
[[ "$answer" == [sSyY] ]] || { echo "Cancelado."; exit 1; }

step "Creando la etiqueta y el borrador de release"
git tag -a "$TAG" -m "OpenIPTV $VERSION_NAME"
git_gh push "$REPO_URL" "refs/tags/$TAG"
gh release create "$TAG" --repo "$REPO" --draft --verify-tag --title "OpenIPTV $VERSION_NAME" \
    --notes-file "$NOTES" "dist/$NAME" "dist/$NAME.sha256"
echo
echo "Borrador creado: revísalo y publícalo en https://github.com/$REPO/releases"
