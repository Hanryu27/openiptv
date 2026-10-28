package io.github.hanryu27.openiptv.core.model

import java.security.MessageDigest

/** Grupo de [Channel.groupTitle] vacío = canal sin grupo. */
const val NO_GROUP = ""

const val HEADER_USER_AGENT = "User-Agent"
const val HEADER_REFERER = "Referer"

data class Channel(
    val id: Long,
    val sourceId: Long,
    val streamUrl: String,
    val name: String,
    val number: Int? = null,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val logoUrl: String? = null,
    val groupTitle: String = NO_GROUP,
    val sortIndex: Int = 0,
    val catchupType: String? = null,
    val catchupDays: Int? = null,
    val catchupSource: String? = null,
    /** Cabeceras HTTP propias del canal; tienen prioridad sobre las de la fuente. */
    val headers: Map<String, String> = emptyMap(),
    val stableKey: String,
    /** Canal de la guía emparejado con este (REQ-EPG-04), o `null` si no hay guía o no se encontró. */
    val epgChannelId: Long? = null,
    /** Desfase de la guía de este canal en minutos (`tvg-shift`); se suma a las horas de la guía. */
    val epgShiftMinutes: Int = 0,
)

data class ChannelGroup(
    val sourceId: Long,
    val title: String,
    val sortIndex: Int,
    val hidden: Boolean,
    val channelCount: Int,
    /** Cuántos de sus canales tienen URL de película o de serie (`/movie/`, `/series/`). */
    val videoCount: Int = 0,
) {
    /** Un grupo de vídeo a la carta: sus URLs lo son o el usuario lo ha marcado para Cine (D40). */
    fun isVod(markedForCinema: Set<String>): Boolean = videoCount > 0 || title in markedForCinema
}

/** Identifica un canal entre refrescos de su lista (REQ-CH-04). */
data class ChannelRef(
    val sourceId: Long,
    val stableKey: String,
)

val Channel.ref: ChannelRef get() = ChannelRef(sourceId, stableKey)

/**
 * Identifica un canal exacto entre refrescos de su lista (REQ-CH-04): `tvg-id` + nombre si hay `tvg-id`, y nombre
 * + URL si no. El nombre forma parte de la clave porque las variantes de calidad de un canal (FHD, HD, SD)
 * suelen compartir `tvg-id` y deben tener su propio favorito.
 */
fun stableKeyOf(
    tvgId: String?,
    name: String,
    url: String,
): String {
    val id = tvgId?.trim().orEmpty()
    if (id.isNotEmpty()) return "tvg:$id|${hash(name)}"
    return "h:" + hash("$name\u0000$url")
}

private fun hash(text: String): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .take(HASH_BYTES)
        .joinToString("") { "%02x".format(it) }

private const val HASH_BYTES = 12
