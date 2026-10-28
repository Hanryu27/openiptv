package io.github.hanryu27.openiptv.core.parser.xtream

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

private fun JsonElement?.primitive(): JsonPrimitive? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }

/** Texto recortado; vacío, `null` o la cadena `"null"` dan `null`. */
internal fun JsonElement?.text(): String? =
    primitive()?.content?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

/** Entero tanto si llega como número como si llega como texto (`"12"`, `"12.0"`). */
internal fun JsonElement?.number(): Long? = text()?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }

/** `true` para `1`, `"1"` y `true`; `false` para `0`, `"0"` y `false`; `null` si no hay valor reconocible. */
internal fun JsonElement?.flag(): Boolean? {
    val value = primitive() ?: return null
    value.booleanOrNull?.let { return it }
    return when (value.content.trim()) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

/** Lista de textos; acepta también una sola cadena con valores separados por comas. */
internal fun JsonElement?.list(): List<String> =
    when (this) {
        is JsonArray -> mapNotNull { it.text() }
        is JsonPrimitive ->
            text()
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
        else -> emptyList()
    }
