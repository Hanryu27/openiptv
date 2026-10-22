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

/** Fila de grupo con su número de canales. */
data class GroupRow(
    val sourceId: Long,
    val title: String,
    val sortIndex: Int,
    val hidden: Boolean,
    val channelCount: Int,
)
