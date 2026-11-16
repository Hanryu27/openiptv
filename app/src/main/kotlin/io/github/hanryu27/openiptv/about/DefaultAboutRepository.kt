package io.github.hanryu27.openiptv.about

import android.content.Context
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.entity.License
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.BuildConfig
import io.github.hanryu27.openiptv.R
import io.github.hanryu27.openiptv.core.domain.repository.AboutRepository
import io.github.hanryu27.openiptv.core.model.AboutInfo
import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary
import io.github.hanryu27.openiptv.core.model.OpenSourceLicense
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Datos de «Acerca de» (D51). La lista de librerías la genera al compilar el plugin AboutLibraries
 * (`res/raw/aboutlibraries.json`); `LICENSE` y `NOTICE` se copian de la raíz del repositorio a `assets/legal/`.
 * Sin red, el plugin no trae el texto de Apache-2.0: es el mismo que `LICENSE`, así que se usa ese.
 */
@Singleton
class DefaultAboutRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AboutRepository {
        override suspend fun about(): AboutInfo =
            withContext(Dispatchers.IO) {
                val license = asset("legal/LICENSE")
                val json =
                    context.resources
                        .openRawResource(
                            R.raw.aboutlibraries,
                        ).bufferedReader()
                        .use { it.readText() }
                AboutInfo(
                    versionName = BuildConfig.VERSION_NAME,
                    sourceCodeUrl = SOURCE_CODE_URL,
                    license = license,
                    notice = asset("legal/NOTICE"),
                    libraries =
                        Libs
                            .Builder()
                            .withJson(json)
                            .build()
                            .libraries
                            .map { it.toModel(apacheText = license) }
                            .let(::mergeSameName),
                )
            }

        private fun asset(path: String) =
            context.assets
                .open(path)
                .bufferedReader()
                .use { it.readText() }

        companion object {
            const val SOURCE_CODE_URL = "https://github.com/Hanryu27/openiptv"
        }
    }

private fun Library.toModel(apacheText: String) =
    OpenSourceLibrary(
        id = uniqueId,
        name = name,
        version = artifactVersion,
        website = website,
        licenses = licenses.map { it.toModel(apacheText) },
    )

private fun License.toModel(apacheText: String) =
    OpenSourceLicense(
        name = name,
        url = url,
        text = licenseText(licenseContent, spdxId, apacheText),
    )

/**
 * Une las librerías que se llaman igual (p. ej. `acra-core` y `acra-dialog`, o Compose de `androidx` y de
 * `org.jetbrains`): la lista muestra una entrada por nombre, con sus versiones y licencias sin repetir. Ordenada por
 * nombre.
 */
internal fun mergeSameName(libraries: List<OpenSourceLibrary>): List<OpenSourceLibrary> =
    libraries
        .groupBy { it.name }
        .map { (_, same) ->
            same.first().copy(
                version =
                    same
                        .mapNotNull { it.version }
                        .distinct()
                        .joinToString(", ")
                        .ifEmpty { null },
                licenses = same.flatMap { it.licenses }.distinctBy { it.name },
            )
        }.sortedBy { it.name.lowercase() }

/**
 * Texto de una licencia: el que trae AboutLibraries o, para Apache-2.0 (que sin red viene sin texto), el de
 * `LICENSE`. Sin clases de AboutLibraries para poder probarlo en la JVM de los tests (su librería es de Java 21).
 */
internal fun licenseText(
    content: String?,
    spdxId: String?,
    apacheText: String,
): String? = content?.takeIf { it.isNotBlank() } ?: apacheText.takeIf { spdxId == APACHE_2_0 }

private const val APACHE_2_0 = "Apache-2.0"
