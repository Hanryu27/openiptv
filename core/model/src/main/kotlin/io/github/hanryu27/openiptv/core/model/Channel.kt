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
)

data class ChannelGroup(
    val sourceId: Long,
    val title: String,
    val sortIndex: Int,
    val hidden: Boolean,
    val channelCount: Int,
)

/** Identifica un canal entre refrescos de su lista (REQ-CH-04). */
data class ChannelRef(
    val sourceId: Long,
    val stableKey: String,
)

val Channel.ref: ChannelRef get() = ChannelRef(sourceId, stableKey)

/** `tvg-id` si existe; si no, un hash de nombre + URL. */
fun stableKeyOf(
    tvgId: String?,
    name: String,
    url: String,
): String {
    val id = tvgId?.trim().orEmpty()
    if (id.isNotEmpty()) return "tvg:$id"
    val digest = MessageDigest.getInstance("SHA-256").digest("$name\u0000$url".toByteArray(Charsets.UTF_8))
    return "h:" + digest.take(HASH_BYTES).joinToString("") { "%02x".format(it) }
}

private const val HASH_BYTES = 12
