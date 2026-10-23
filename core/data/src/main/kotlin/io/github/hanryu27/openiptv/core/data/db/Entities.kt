package io.github.hanryu27.openiptv.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val name: String,
    /** URL de la lista (M3U_URL) o URI del documento (M3U_FILE). */
    val location: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val refreshIntervalHours: Int = 0,
    val lastRefreshAt: Long? = null,
    val lastError: String? = null,
    /** Solo Xtream: usuario; la contraseña va cifrada aparte, referenciada por [credentialRef]. */
    val username: String? = null,
    val credentialRef: String? = null,
    @ColumnInfo(defaultValue = "'m3u8'") val outputFormat: String = "m3u8",
    val accountStatus: String? = null,
    val accountExpiresAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val accountTrial: Boolean = false,
    val accountMaxConnections: Int? = null,
    /** Extensiones de salida permitidas, separadas por comas. */
    val accountFormats: String? = null,
    /** Zona horaria del servidor Xtream, para el catch-up. */
    val accountTimezone: String? = null,
    /** URL(s) de la guía escritas por el usuario, separadas por comas. */
    val epgUrl: String? = null,
    /** URLs de la guía declaradas por la lista (`url-tvg`), una por línea. */
    val detectedEpgUrls: String? = null,
    val epgRefreshedAt: Long? = null,
    val epgError: String? = null,
)

@Entity(
    tableName = "channels",
    foreignKeys = [
        ForeignKey(
            entity = SourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("sourceId", "groupTitle"),
        Index("sourceId", "stableKey"),
        Index("name"),
    ],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val streamUrl: String,
    val name: String,
    /** [name] sin tildes y en minúsculas; es lo que indexa la tabla FTS. */
    val searchName: String,
    val number: Int? = null,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val logoUrl: String? = null,
    /** Cadena vacía = sin grupo. */
    val groupTitle: String,
    val sortIndex: Int,
    val catchupType: String? = null,
    val catchupDays: Int? = null,
    val catchupSource: String? = null,
    val headersJson: String? = null,
    val stableKey: String,
    /** Canal de la guía emparejado (`EpgChannelEntity.id`); lo calcula `EpgLinker` tras cada importación. */
    val epgChannelId: Long? = null,
    @ColumnInfo(defaultValue = "0") val epgShiftMinutes: Int = 0,
)

@Fts4(contentEntity = ChannelEntity::class)
@Entity(tableName = "channels_fts")
data class ChannelFtsEntity(
    @ColumnInfo(name = "searchName") val searchName: String,
)

@Entity(
    tableName = "groups",
    primaryKeys = ["sourceId", "title"],
    foreignKeys = [
        ForeignKey(
            entity = SourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class GroupEntity(
    val sourceId: Long,
    val title: String,
    val sortIndex: Int,
    val hidden: Boolean = false,
)

@Entity(
    tableName = "favorites",
    primaryKeys = ["sourceId", "stableKey"],
    foreignKeys = [
        ForeignKey(
            entity = SourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FavoriteEntity(
    val sourceId: Long,
    val stableKey: String,
    val position: Int,
)

@Entity(
    tableName = "recents",
    primaryKeys = ["sourceId", "stableKey"],
    foreignKeys = [
        ForeignKey(
            entity = SourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("lastPlayedAt")],
)
data class RecentEntity(
    val sourceId: Long,
    val stableKey: String,
    val lastPlayedAt: Long,
)

/**
 * Canal de una guía XMLTV importada para una fuente. Solo se guardan los que emparejan con algún canal de la lista.
 * [batch] identifica la importación que lo creó: al terminar una nueva se borran las filas de las anteriores.
 */
@Entity(
    tableName = "epg_channels",
    foreignKeys = [
        ForeignKey(
            entity = SourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sourceId", "batch")],
)
data class EpgChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val xmltvId: String,
    val displayName: String,
    val iconUrl: String? = null,
    val batch: Long,
)

/** Programa de la guía. Las horas son milisegundos UTC, tal y como vienen en el fichero (sin `tvg-shift`). */
@Entity(
    tableName = "programmes",
    foreignKeys = [
        ForeignKey(
            entity = EpgChannelEntity::class,
            parentColumns = ["id"],
            childColumns = ["epgChannelId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("epgChannelId", "start")],
)
data class ProgrammeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epgChannelId: Long,
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String? = null,
    val category: String? = null,
)

/** Un grupo de una lista con cuántos de sus canales tienen URL de película o de serie. */
data class VideoGroupRow(
    val title: String,
    val movies: Int,
    val series: Int,
    val total: Int,
)

/** Fila de grupo con su número de canales. */
data class GroupRow(
    val sourceId: Long,
    val title: String,
    val sortIndex: Int,
    val hidden: Boolean,
    val channelCount: Int,
    val videoCount: Int,
)

/** Lo que hace falta de un canal para emparejarlo con la guía. */
data class EpgCandidateRow(
    val id: Long,
    val tvgId: String?,
    val tvgName: String?,
    val name: String,
    val epgChannelId: Long?,
)

/** Estado de la cuenta Xtream que se guarda tras un login correcto (actualización parcial de [SourceEntity]). */
data class AccountUpdate(
    val id: Long,
    val accountStatus: String?,
    val accountExpiresAt: Long?,
    val accountTrial: Boolean,
    val accountMaxConnections: Int?,
    val accountFormats: String?,
    val accountTimezone: String?,
)
