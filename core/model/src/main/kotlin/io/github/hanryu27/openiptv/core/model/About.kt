package io.github.hanryu27.openiptv.core.model

/** Lo que muestra la pantalla «Acerca de»: versión, licencia del proyecto, avisos y código de terceros. */
data class AboutInfo(
    val versionName: String,
    val sourceCodeUrl: String,
    /** Texto de `LICENSE` (Apache-2.0). */
    val license: String,
    /** Texto de `NOTICE`: el aviso del proyecto y el código de terceros que incluye. */
    val notice: String,
    /** Librerías de código abierto del APK, ordenadas por nombre. */
    val libraries: List<OpenSourceLibrary>,
)

data class OpenSourceLibrary(
    /** `grupo:artefacto`; único aunque dos librerías se llamen igual (p. ej. `acra-core` y `acra-dialog`). */
    val id: String,
    val name: String,
    val version: String?,
    val website: String?,
    val licenses: List<OpenSourceLicense>,
)

data class OpenSourceLicense(
    val name: String,
    val url: String?,
    /** Texto completo, si se conoce; si no, basta con [url]. */
    val text: String?,
)
