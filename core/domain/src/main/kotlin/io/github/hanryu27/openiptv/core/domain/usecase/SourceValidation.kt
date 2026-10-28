package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.model.SourceFieldError
import io.github.hanryu27.openiptv.core.model.SourceType
import java.net.URI
import java.net.URISyntaxException

/** Comprobaciones previas al guardado de una fuente, sin tocar la red. */
object SourceValidation {
    /**
     * [passwordRequired] es `true` al crear una cuenta Xtream (o si la guardada se perdió); al editar, dejar la
     * contraseña en blanco significa conservar la actual. [epgUrl] puede llevar varias direcciones separadas por
     * comas.
     */
    @Suppress("LongParameterList")
    fun validate(
        type: SourceType,
        name: String,
        location: String,
        username: String = "",
        password: String = "",
        passwordRequired: Boolean = true,
        epgUrl: String = "",
    ): Map<Field, SourceFieldError> =
        buildMap {
            if (name.isBlank()) put(Field.NAME, SourceFieldError.NAME_REQUIRED)
            when (type) {
                SourceType.M3U_URL -> urlError(location)?.let { put(Field.LOCATION, it) }
                SourceType.M3U_FILE ->
                    if (location.isBlank()) put(Field.LOCATION, SourceFieldError.FILE_REQUIRED)
                SourceType.XTREAM -> {
                    urlError(location)?.let { put(Field.LOCATION, it) }
                    if (username.isBlank()) put(Field.USERNAME, SourceFieldError.USERNAME_REQUIRED)
                    if (passwordRequired && password.isEmpty()) {
                        put(Field.PASSWORD, SourceFieldError.PASSWORD_REQUIRED)
                    }
                }
            }
            val badEpg =
                epgUrl
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .any { urlError(it) != null }
            if (badEpg) put(Field.EPG_URL, SourceFieldError.URL_INVALID)
        }

    enum class Field { NAME, LOCATION, USERNAME, PASSWORD, EPG_URL }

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
        return if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrEmpty()) {
            null
        } else {
            SourceFieldError.URL_INVALID
        }
    }
}
