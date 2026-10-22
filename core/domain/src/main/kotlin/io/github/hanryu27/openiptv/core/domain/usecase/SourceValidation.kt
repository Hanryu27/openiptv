package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.model.SourceType
import java.net.URI
import java.net.URISyntaxException

enum class SourceFieldError { NAME_REQUIRED, URL_REQUIRED, URL_INVALID, FILE_REQUIRED }

/** Comprobaciones previas al guardado de una fuente, sin tocar la red. */
object SourceValidation {
    fun validate(
        type: SourceType,
        name: String,
        location: String,
    ): Map<Field, SourceFieldError> =
        buildMap {
            if (name.isBlank()) put(Field.NAME, SourceFieldError.NAME_REQUIRED)
            when (type) {
                SourceType.M3U_URL -> urlError(location)?.let { put(Field.LOCATION, it) }
                SourceType.M3U_FILE ->
                    if (location.isBlank()) put(Field.LOCATION, SourceFieldError.FILE_REQUIRED)
            }
        }

    enum class Field { NAME, LOCATION }

    private fun urlError(raw: String): SourceFieldError? {
        val value = raw.trim()
        if (value.isEmpty()) return SourceFieldError.URL_REQUIRED
        val uri =
            try {
                URI(value)
            } catch (_: URISyntaxException) {
                return SourceFieldError.URL_INVALID
            }
        val scheme = uri.scheme?.lowercase()
        return if ((scheme == "http" || scheme == "https") &&
            !uri.host.isNullOrEmpty()
        ) {
            null
        } else {
            SourceFieldError.URL_INVALID
        }
    }
}
