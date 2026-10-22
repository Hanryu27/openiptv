plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.hanryu27.openiptv.core.data"
}

dependencies {
    implementation(project(":core:parser"))
    implementation(project(":core:model"))
}
