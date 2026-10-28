package io.github.hanryu27.openiptv.core.data.backup

import kotlinx.serialization.Serializable

/**
 * Formato JSON de la copia de seguridad (REQ-NF-06). Las contraseñas de Xtream no se exportan (D30). Los favoritos y
 * el ajuste de fuente activa se refieren a las fuentes por su posición en [sources], porque los `id` de la base de
 * datos no valen en otro dispositivo.
 */
@Serializable
internal data class BackupFile(
    val app: String = APP_ID,
    val version: Int = VERSION,
    val exportedAt: Long = 0,
    val sources: List<BackupSource> = emptyList(),
    /** En el orden elegido por el usuario. */
    val favorites: List<BackupFavorite> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
) {
    companion object {
        const val APP_ID = "openiptv"
        const val VERSION = 1
    }
}

@Serializable
internal data class BackupSource(
    val type: String,
    val name: String,
    val location: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val refreshIntervalHours: Int = 0,
    val username: String? = null,
    val outputFormat: String = "m3u8",
    val epgUrl: String? = null,
    val hiddenGroups: List<String> = emptyList(),
)

@Serializable
internal data class BackupFavorite(
    val source: Int,
    val key: String,
)

@Serializable
internal data class BackupSettings(
    /** Posición en `sources` de la fuente activa, o `null` para «todas». */
    val activeSource: Int? = null,
    val audioOnlyByDefault: Boolean = false,
)
