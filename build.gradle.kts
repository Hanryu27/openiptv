import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.aboutlibraries.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val javaVersion = 17
val androidSdk = 37

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    source.setFrom(files("build.gradle.kts", "settings.gradle.kts"))
}

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    detekt {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        parallel = true
    }

    // Detekt 1.23 analyses with its own Kotlin 2.0 compiler; keep its jvmTarget in sync with ours.
    tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
        jvmTarget = javaVersion.toString()
    }

    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinProjectExtension> { jvmToolchain(javaVersion) }
    }

    pluginManager.withPlugin("com.android.base") {
        extensions.configure<CommonExtension> {
            compileSdk = androidSdk
            defaultConfig.minSdk = 26
            compileOptions.sourceCompatibility = JavaVersion.toVersion(javaVersion)
            compileOptions.targetCompatibility = JavaVersion.toVersion(javaVersion)
            lint.warningsAsErrors = true
            lint.abortOnError = true
            lint.checkDependencies = false
            // lifecycle-runtime 2.11.0 trae reglas de lint que el lint de AGP 9.5.0 no puede cargar (usan una API de
            // Kotlin retirada). Solo afecta a UnsafeLifecycleWhenUsage y RepeatOnLifecycleWrongUsage, que no se usan.
            lint.disable += "ObsoleteLintCustomCheck"
            // «Hay una versión más nueva» depende de la fecha: un commit que hoy pasa fallaría mañana sin cambiar nada,
            // y eso rompe la release y la compilación reproducible (F-Droid). Las versiones se revisan a mano.
            lint.disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        }
        tasks.withType<KotlinCompile>().configureEach {
            compilerOptions.jvmTarget.set(JvmTarget.fromTarget(javaVersion.toString()))
        }
    }

    pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> {
            defaultConfig.targetSdk = androidSdk
        }
    }
}
