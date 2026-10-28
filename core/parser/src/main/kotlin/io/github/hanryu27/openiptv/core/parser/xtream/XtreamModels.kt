package io.github.hanryu27.openiptv.core.parser.xtream

/** Respuesta de `player_api.php` sin acción: estado de la cuenta (REQ-SRC-07). */
data class XtreamAccountInfo(
    /** `true` si el servidor aceptó el usuario y la contraseña. */
    val authenticated: Boolean,
    /** Estado que informa el servidor (`Active`, `Expired`, `Banned`, `Disabled`...), o `null` si no lo dice. */
    val status: String?,
    /** Caducidad en segundos desde la época Unix; `null` = sin caducidad o no informada. */
    val expiresAtEpochSeconds: Long?,
    val isTrial: Boolean,
    val activeConnections: Int?,
    val maxConnections: Int?,
    /** Formatos de salida permitidos (`m3u8`, `ts`...), en minúsculas. Vacío si el servidor no los indica. */
    val allowedFormats: List<String>,
) {
    /** `true` si el estado es `Active` o el servidor no informa de ninguno. */
    val isActive: Boolean get() = status == null || status.equals(STATUS_ACTIVE, ignoreCase = true)

    companion object {
        const val STATUS_ACTIVE = "Active"
    }
}

/** Categoría de `get_live_categories`. */
data class XtreamCategory(
    val id: String,
    val name: String,
)

/** Canal de `get_live_streams`. */
data class XtreamLiveStream(
    val streamId: Long,
    val name: String,
    val number: Int?,
    val iconUrl: String?,
    /** Identificador del canal en la EPG (`tvg-id`). */
    val epgChannelId: String?,
    val categoryId: String?,
    /** `true` si el canal ofrece archivo (`tv_archive`), para el catch-up de F4. */
    val hasArchive: Boolean,
    val archiveDays: Int?,
)
