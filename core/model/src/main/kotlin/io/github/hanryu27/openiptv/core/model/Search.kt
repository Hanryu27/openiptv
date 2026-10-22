package io.github.hanryu27.openiptv.core.model

import java.text.Normalizer
import java.util.Locale

private val COMBINING_MARKS = Regex("\\p{M}+")

/** Minúsculas y sin tildes, para búsquedas insensibles a ambas. */
fun String.normalizeForSearch(): String =
    Normalizer
        .normalize(this, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase(Locale.ROOT)
        .trim()
