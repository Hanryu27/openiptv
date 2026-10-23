package io.github.hanryu27.openiptv.core.model

enum class SourceType { M3U_URL, M3U_FILE, XTREAM }

/** Formato de los streams en directo de una cuenta Xtream (REQ-XT-04). */
enum class XtreamFormat(
    val extension: String,
) {
    M3U8("m3u8"),
    TS("ts"),
    ;

    companion object {
        fun fromExtension(value: String?): XtreamFormat = entries.firstOrNull { it.extension == value } ?: M3U8

        /**
         * El formato a usar: el [preferred] si el servidor lo permite o no dice cuáles permite; si no, el otro que
         * sí permita.
         */
        fun choose(
            preferred: XtreamFormat,
            allowed: List<String>,
        ): XtreamFormat {
            if (allowed.isEmpty() || preferred.extension in allowed) return preferred
            return entries.firstOrNull { it.extension in allowed } ?: preferred
        }
    }
}

/** Estado de una cuenta Xtream tal y como lo informó el servidor en el último login (REQ-SRC-07). */
data class XtreamAccount(
    /** `Active`, `Expired`, `Banned`... o `null` si el servidor no lo dice. */
    val status: String?,
    /** Caducidad en milisegundos desde la época Unix; `null` = sin caducidad. */
    val expiresAt: Long?,
    val isTrial: Boolean,
    val maxConnections: Int?,
    /** Extensiones de salida permitidas (`m3u8`, `ts`...). */
    val allowedFormats: List<String>,
    /** Zona horaria del servidor (p. ej. `Europe/Madrid`), que usa el catch-up; `null` si no la informó. */
    val timezone: String? = null,
) {
    val isActive: Boolean get() = status == null || status.equals("Active", ignoreCase = true)
}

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

/**
 * Una lista del usuario. [location] es la URL (`M3U_URL`), el URI del documento (`M3U_FILE`) o la dirección del
 * servidor (`XTREAM`). La contraseña de Xtream no está aquí: se guarda cifrada y [credentialRef] la referencia.
 */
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
    val username: String? = null,
    val credentialRef: String? = null,
    val outputFormat: XtreamFormat = XtreamFormat.M3U8,
    val account: XtreamAccount? = null,
    /** URL(s) de la guía XMLTV escritas por el usuario, separadas por comas; mandan sobre las de la lista. */
    val epgUrl: String? = null,
    /** URLs de la guía declaradas por la propia lista (`url-tvg`) en su última importación. */
    val detectedEpgUrls: List<String> = emptyList(),
    val epgRefreshedAt: Long? = null,
    val epgError: ImportError? = null,
) {
    /** `true` si la fuente tiene alguna guía que importar (las cuentas Xtream siempre la tienen: `xmltv.php`). */
    val hasEpg: Boolean get() = type == SourceType.XTREAM || !epgUrl.isNullOrBlank() || detectedEpgUrls.isNotEmpty()
}

/**
 * Datos para crear o editar una fuente; el [id] lo asigna la base de datos. [password] es la contraseña de Xtream en
 * claro, solo de paso hacia el almacén cifrado; `null` al editar significa «no cambiarla».
 */
data class SourceDraft(
    val type: SourceType,
    val name: String,
    val location: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val refreshInterval: RefreshInterval = RefreshInterval.OFF,
    val username: String? = null,
    val password: String? = null,
    val outputFormat: XtreamFormat = XtreamFormat.M3U8,
    val epgUrl: String? = null,
) {
    // La contraseña no debe acabar en un log por un `toString` accidental.
    override fun toString(): String = "SourceDraft(type=$type, name=$name)"
}
