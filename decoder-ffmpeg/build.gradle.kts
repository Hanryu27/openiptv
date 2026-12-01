plugins {
    alias(libs.plugins.android.library)
}

/**
 * Extensión FFmpeg de Media3 (F4d): `FfmpegAudioRenderer` decodifica AC3, E-AC3 y MP2 cuando el dispositivo no puede.
 * Las clases Java y el código JNI son los del módulo `decoder_ffmpeg` de Media3 (Apache 2.0), copiados aquí porque
 * Media3 no lo publica en Maven; la librería FFmpeg en sí (LGPL) se compila con `tools/build-ffmpeg.sh` y no se sube
 * al repositorio. Sin ella el módulo no compila código nativo y el renderizador queda desactivado: la app usa solo
 * los decodificadores del dispositivo. Ver `docs/ffmpeg.md`.
 */
android {
    namespace = "io.github.hanryu27.openiptv.decoder.ffmpeg"

    // El código de Media3 usa su API inestable (`@UnstableApi`) y no es nuestro: no se analiza con nuestras reglas.
    lint.disable += listOf("UnsafeOptInUsageError", "MissingPermission", "DefaultLocale", "NewApi")
    lint.warningsAsErrors = false

    defaultConfig.consumerProguardFiles("consumer-rules.pro")

    // La parte nativa solo se configura si FFmpeg ya está compilado, para no romper la compilación normal.
    if (file("src/main/jni/ffmpeg/android-libs").exists()) {
        ndkVersion = "26.3.11579264"
        externalNativeBuild.cmake {
            path = file("src/main/jni/CMakeLists.txt")
            version = "3.22.1"
        }
        // Páginas de 16 KB (Android 15+): la librería nativa debe poder cargarse en ellas. Sin build ID, para que la
        // compilación sea reproducible desde cualquier carpeta (D58).
        defaultConfig.externalNativeBuild.cmake.arguments(
            "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 -Wl,--build-id=none",
        )
    }
}

dependencies {
    api(libs.androidx.media3.decoder)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.annotation)
    // Anotaciones de nulabilidad del código de Media3; solo hacen falta para compilar.
    compileOnly(libs.checker.qual)
}
