plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.domain"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:model"))
}
