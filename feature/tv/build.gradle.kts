plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.hanryu27.openiptv.feature.tv"

    // Los recursos de todos los módulos se fusionan en el APK: sin prefijo chocarían con los de feature:mobile.
    resourcePrefix = "tv_"

    // Media3 marca como inestable parte de la API de su UI en Compose.
    lint.disable += "UnsafeOptInUsageError"
}

dependencies {
    api(project(":core:ui"))
    api(project(":core:presentation"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.media3.ui.compose)
}
