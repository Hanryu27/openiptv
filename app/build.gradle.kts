import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.aboutlibraries.android)
}

android {
    namespace = "io.github.hanryu27.openiptv"

    defaultConfig {
        applicationId = "io.github.hanryu27.openiptv"
        versionCode = 1
        versionName = "0.1.0"

        // Informes de fallos como incidencias de GitHub (D46). En debug solo si se piden, para no abrirlas al desarrollar.
        buildConfigField("boolean", "CRASH_REPORTS", crashReportsInDebug().toString())
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("es", "en")
    }

    buildTypes {
        release {
            buildConfigField("boolean", "CRASH_REPORTS", "true")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

// `LICENSE` y `NOTICE` de la raíz van al APK (`assets/legal/`) para la pantalla «Acerca de»: una sola copia de cada uno.
abstract class CopyLegalFiles : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val files: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val legal = outputDir.get().dir("legal").asFile
        legal.deleteRecursively()
        legal.mkdirs()
        files.forEach { it.copyTo(legal.resolve(it.name)) }
    }
}

val legalFiles =
    tasks.register<CopyLegalFiles>("copyLegalFiles") {
        files.from(rootProject.file("LICENSE"), rootProject.file("NOTICE"))
        outputDir.set(layout.buildDirectory.dir("generated/legal"))
    }

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(legalFiles, CopyLegalFiles::outputDir)
}

// Lista de librerías de la pantalla «Acerca de» (D51), generada al compilar. Sin red: la compilación no depende de
// servicios externos y es reproducible (F-Droid). Las librerías que no vienen de Maven están en `aboutlibraries/`.
aboutLibraries {
    offlineMode = true
    collect {
        configPath = file("aboutlibraries")
        filterVariants.add("release")
    }
    export {
        excludeFields.addAll("developers", "funding", "description", "organization", "scm")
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
    implementation(libs.acra.core)
    implementation(libs.acra.dialog)
    implementation(libs.aboutlibraries.core)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.serialization.json)
}

/** `openiptv.crashReports=true` en `-P`, en `~/.gradle/gradle.properties` o en `local.properties`. */
fun crashReportsInDebug(): Boolean {
    val key = "openiptv.crashReports"
    val local = rootProject.file("local.properties")
    val value =
        providers.gradleProperty(key).orNull
            ?: local
                .takeIf { it.isFile }
                ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty(key) }
    return value?.trim().toBoolean()
}
