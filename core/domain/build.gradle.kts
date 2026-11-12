plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.domain"
}

dependencies {
    api(project(":core:model"))
    // `PlaybackController.player` expone el `Player` de Media3 para pintar el vídeo.
    api(libs.androidx.media3.common)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
}
