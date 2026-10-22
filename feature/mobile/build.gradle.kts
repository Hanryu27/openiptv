plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.hanryu27.openiptv.feature.mobile"
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:domain"))
}
