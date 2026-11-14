plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.playback"

    testOptions.unitTests.isIncludeAndroidResources = true

    // Media3 marca como inestables partes de su API que todas las apps usan (DataSource, MediaSource...).
    lint.disable += "UnsafeOptInUsageError"
}

dependencies {
    api(project(":core:domain"))
    api(project(":core:model"))
    implementation(project(":core:data"))

    api(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.rtsp)
    // Su cliente RTMP se compila aquí (`:rtmp-client`, D48): el de Maven no carga en páginas de 16 KB.
    implementation(libs.androidx.media3.datasource.rtmp) { exclude(group = "io.antmedia", module = "rtmp-client") }
    implementation(project(":rtmp-client"))
    // El renderizador FFmpeg lo carga por reflexión `DefaultRenderersFactory`; hace falta en el APK, no al compilar.
    runtimeOnly(project(":decoder-ffmpeg"))
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.okhttp)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}
