plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.playback"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:model"))
}
