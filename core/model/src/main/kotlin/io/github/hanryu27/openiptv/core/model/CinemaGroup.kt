package io.github.hanryu27.openiptv.core.model

/** Un grupo de una fuente marcado para Cine. */
data class CinemaGroup(
    val sourceId: Long,
    val title: String,
) {
    fun encoded() = "$sourceId|$title"

    companion object {
        fun parse(text: String): CinemaGroup? {
            val id = text.substringBefore('|').toLongOrNull() ?: return null
            return if ('|' in text) CinemaGroup(id, text.substringAfter('|')) else null
        }
    }
}
