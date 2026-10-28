package io.github.hanryu27.openiptv.core.model

/** Qué falla en un campo del formulario de una fuente. */
enum class SourceFieldError {
    NAME_REQUIRED,
    URL_REQUIRED,
    URL_INVALID,
    FILE_REQUIRED,
    USERNAME_REQUIRED,
    PASSWORD_REQUIRED,
}
