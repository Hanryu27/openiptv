plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.presentation"

    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    api(project(":core:domain"))
    // Temporal: `CinemaGroup` sigue en :core:data y aparece en firmas de casos de uso.
    implementation(project(":core:data"))

    api(libs.androidx.lifecycle.viewmodel)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.androidx.room.ktx)
    testImplementation(libs.androidx.datastore.preferences)
    // Los tests de ViewModels son de integración: montan Room y los repositorios reales.
    testImplementation(project(":core:data"))
}
