package io.github.hanryu27.openiptv.core.model

enum class SourceType { M3U_URL, M3U_FILE }

enum class RefreshInterval(
    val hours: Int,
) {
    OFF(0),
    HOURS_6(6),
    HOURS_12(12),
    HOURS_24(24),
    ;

    companion object {
        fun fromHours(hours: Int): RefreshInterval = entries.firstOrNull { it.hours == hours } ?: OFF
    }
}

/** Una lista del usuario. [location] es la URL (`M3U_URL`) o el URI del documento (`M3U_FILE`). */
data class Source(
    val id: Long,
    val type: SourceType,
    val name: String,
    val location: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val refreshInterval: RefreshInterval = RefreshInterval.OFF,
    val lastRefreshAt: Long? = null,
    val lastError: ImportError? = null,
)

/** Datos para crear o editar una fuente; el [id] lo asigna la base de datos. */
data class SourceDraft(
    val type: SourceType,
    val name: String,
    val location: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val refreshInterval: RefreshInterval = RefreshInterval.OFF,
)
