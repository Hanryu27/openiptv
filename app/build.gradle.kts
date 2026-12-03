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
    // El NDK de los módulos nativos: sin él, AGP no puede quitar los símbolos de depuración de las librerías y las
    // empaqueta con la ruta de la carpeta de compilación dentro (D58).
    ndkVersion = "26.3.11579264"

    defaultConfig {
        applicationId = "io.github.hanryu27.openiptv"
        // Versión de la app (D53): SemVer `X.Y.Z` y su versionCode, los dos literales para que F-Droid los lea al
        // buscar versiones nuevas. Más abajo se comprueba que el versionCode sigue la fórmula.
        versionCode = 101
        versionName = "0.1.1"

        // Informes de fallos como incidencias de GitHub (D46). En debug solo si se piden, para no abrirlas al desarrollar.
        buildConfigField("boolean", "CRASH_REPORTS", crashReportsInDebug().toString())
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("es", "en")
    }

    // Sin el bloque de dependencias cifrado para Google Play (D55): cambia en cada compilación, así que el APK no
    // sería reproducible, y F-Droid no acepta un bloque que solo Google puede leer.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Firma de la release (D52): solo si están las propiedades `openiptv.signing.*` (en `~/.gradle/gradle.properties`
    // o como `ORG_GRADLE_PROJECT_openiptv.signing.*` en el CI). Sin ellas el APK release sale sin firmar, como en el
    // CI o en F-Droid, que firma con su propia clave. La clave y sus contraseñas nunca van al repositorio.
    val signing = releaseSigning()
    if (signing != null) {
        signingConfigs.create("release") {
            storeFile = file(signing.getValue("storeFile"))
            storePassword = signing.getValue("storePassword")
            keyAlias = signing.getValue("keyAlias")
            keyPassword = signing.getValue("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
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

/**
 * Las cuatro propiedades `openiptv.signing.{storeFile,storePassword,keyAlias,keyPassword}`, o `null` si no hay
 * ninguna. Si solo faltan algunas, falla: mejor un error claro que un APK release sin firmar por descuido.
 */
fun releaseSigning(): Map<String, String>? {
    val keys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    val values = keys.associateWith { signingProperty(it) }
    if (values.values.all { it == null }) return null
    val missing = values.filterValues { it == null }.keys
    require(missing.isEmpty()) { "Faltan propiedades de firma: ${missing.joinToString { "openiptv.signing.$it" }}" }
    return values.mapValues { it.value!! }
}

fun signingProperty(key: String): String? =
    providers.gradleProperty("openiptv.signing.$key").orNull?.takeIf(String::isNotBlank)

// El versionCode sigue la fórmula de versionCodeOf (D53): si no, la compilación falla.
android.defaultConfig.let { config ->
    val expected = versionCodeOf(requireNotNull(config.versionName))
    check(config.versionCode == expected) {
        "versionCode debe ser $expected para versionName ${config.versionName} (D53)"
    }
}

/**
 * `X.Y.Z` → `X * 10000 + Y * 100 + Z` (D53): cada versión publicada tiene un versionCode mayor que la anterior sin
 * depender de git. `Y` y `Z` van de 0 a 99.
 */
fun versionCodeOf(version: String): Int {
    val match = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(version)
    require(match != null) { "La versión debe ser X.Y.Z: $version" }
    val (major, minor, patch) = match.destructured.toList().map(String::toInt)
    require(minor in 0..99 && patch in 0..99) { "Y y Z deben estar entre 0 y 99: $version" }
    return major * 10000 + minor * 100 + patch
}
