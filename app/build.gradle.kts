import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "io.github.hanryu27.openiptv"

    defaultConfig {
        applicationId = "io.github.hanryu27.openiptv"
        versionCode = 1
        versionName = "0.1.0"

        // Dirección a la que van los informes de fallos (D46). Sin ella, la app no los ofrece.
        buildConfigField("String", "CRASH_REPORT_EMAIL", "\"${crashReportEmail()}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("es", "en")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(project(":feature:mobile"))
    implementation(project(":feature:tv"))
    implementation(project(":core:ui"))
    implementation(project(":core:domain"))
    implementation(project(":core:playback"))
    implementation(project(":core:data"))
    implementation(project(":core:model"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.coil.network.okhttp)
    implementation(libs.acra.mail)
    implementation(libs.acra.dialog)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
}

/**
 * `openiptv.crashReportEmail` de `-P`, de `~/.gradle/gradle.properties` o de `local.properties`: nunca del
 * repositorio. Vacío si no está.
 */
fun crashReportEmail(): String {
    val key = "openiptv.crashReportEmail"
    val local = rootProject.file("local.properties")
    val value =
        providers.gradleProperty(key).orNull
            ?: local
                .takeIf { it.isFile }
                ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty(key) }
    // Va dentro de un literal de BuildConfig: fuera comillas y barras.
    return value.orEmpty().trim().filterNot { it == '"' || it == '\\' }
}
