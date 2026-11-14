plugins {
    alias(libs.plugins.android.library)
}

/**
 * Cliente RTMP que usa `media3-datasource-rtmp` (`io.antmedia.rtmp_client.RtmpClient`), compilado desde su código
 * fuente en lugar de la dependencia `io.antmedia:rtmp-client:3.2.0` de Maven, cuya `librtmp-jni.so` está alineada a
 * 4 KB y no carga en dispositivos con páginas de 16 KB. Ver `README.md` y la decisión D48.
 */
android {
    namespace = "io.antmedia.rtmp_client"
    ndkVersion = "26.3.11579264"

    externalNativeBuild.cmake {
        path = file("CMakeLists.txt")
        version = "3.22.1"
    }

    // El código no es nuestro: se copia tal cual y no se analiza con nuestras reglas.
    lint.warningsAsErrors = false
}
