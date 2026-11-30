package io.github.hanryu27.openiptv.core.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {
    @Query("SELECT * FROM sources ORDER BY id")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources ORDER BY id")
    suspend fun getAll(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: Long): SourceEntity?

    @Insert
    suspend fun insert(source: SourceEntity): Long

    @Update
    suspend fun update(source: SourceEntity)

    @Delete
    suspend fun delete(source: SourceEntity)

    @Query("UPDATE sources SET lastRefreshAt = :refreshedAt, lastError = :error WHERE id = :id")
    suspend fun setRefreshResult(
        id: Long,
        refreshedAt: Long?,
        error: String?,
    )

    @Query("UPDATE sources SET lastError = :error WHERE id = :id")
    suspend fun setError(
        id: Long,
        error: String?,
    )

    @Update(entity = SourceEntity::class)
    suspend fun setAccount(account: AccountUpdate)

    @Query("UPDATE sources SET detectedEpgUrls = :urls WHERE id = :id")
    suspend fun setDetectedEpgUrls(
        id: Long,
        urls: String?,
    )

    @Query("UPDATE sources SET epgRefreshedAt = :refreshedAt, epgError = NULL WHERE id = :id")
    suspend fun setEpgRefreshed(
        id: Long,
        refreshedAt: Long,
    )

    /** Anota un fallo de la guía sin tocar la fecha de la última importación correcta. */
    @Query("UPDATE sources SET epgError = :error WHERE id = :id")
    suspend fun setEpgError(
        id: Long,
        error: String?,
    )
}

@Dao
interface ChannelDao {
    @Insert
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: Long)

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun get(id: Long): ChannelEntity?

    @Query("SELECT * FROM channels WHERE id = :id")
    fun observe(id: Long): Flow<ChannelEntity?>

    @Query("SELECT * FROM channels WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ChannelEntity>

    @Query(
        """
        SELECT * FROM channels
        WHERE (:sourceId IS NULL OR sourceId = :sourceId) AND groupTitle = :group
        ORDER BY sourceId, sortIndex
        """,
    )
    fun observeByGroup(
        sourceId: Long?,
        group: String,
    ): Flow<List<ChannelEntity>>

    /**
     * Canales de grupos no ocultos, sin los de los grupos [excluded]: no se leen sus filas (pueden ser miles de
     * películas). SQLite acepta `NOT IN ()` vacío.
     */
    @Query(
        """
        SELECT c.* FROM channels c
        WHERE (:sourceId IS NULL OR c.sourceId = :sourceId)
          AND c.groupTitle NOT IN (:excluded)
          AND NOT EXISTS (
            SELECT 1 FROM groups g WHERE g.sourceId = c.sourceId AND g.title = c.groupTitle AND g.hidden = 1
          )
        ORDER BY c.sourceId, c.sortIndex
        """,
    )
    fun observeVisible(
        sourceId: Long?,
        excluded: Collection<String>,
    ): Flow<List<ChannelEntity>>

    /** [match] es una expresión FTS ya saneada (ver `SearchQuery`). */
    @Query(
        """
        SELECT c.* FROM channels c
        WHERE c.id IN (SELECT docid FROM channels_fts WHERE channels_fts MATCH :match)
          AND (:sourceId IS NULL OR c.sourceId = :sourceId)
          AND NOT EXISTS (
            SELECT 1 FROM groups g WHERE g.sourceId = c.sourceId AND g.title = c.groupTitle AND g.hidden = 1
          )
        ORDER BY c.sourceId, c.sortIndex
        LIMIT :limit
        """,
    )
    fun search(
        match: String,
        sourceId: Long?,
        limit: Int,
    ): Flow<List<ChannelEntity>>

    /** Grupos visibles de [sourceId] con el número de canales de película y de serie (URL `/movie/` o `/series/`). */
    @Query(
        """
        SELECT c.groupTitle AS title,
               SUM(c.streamUrl LIKE '%/movie/%') AS movies,
               SUM(c.streamUrl LIKE '%/series/%') AS series,
               COUNT(*) AS total
        FROM channels c
        WHERE c.sourceId = :sourceId
          AND NOT EXISTS (
            SELECT 1 FROM groups g WHERE g.sourceId = c.sourceId AND g.title = c.groupTitle AND g.hidden = 1
          )
        GROUP BY c.groupTitle
        ORDER BY MIN(c.sortIndex)
        """,
    )
    suspend fun videoGroups(sourceId: Long): List<VideoGroupRow>

    @Query("SELECT * FROM channels WHERE sourceId = :sourceId AND groupTitle IN (:groups) ORDER BY sortIndex")
    suspend fun inGroups(
        sourceId: Long,
        groups: List<String>,
    ): List<ChannelEntity>

    @Query("SELECT COUNT(*) FROM channels WHERE sourceId = :sourceId")
    suspend fun countBySource(sourceId: Long): Int

    @Query("SELECT id, tvgId, tvgName, name, epgChannelId FROM channels WHERE sourceId = :sourceId")
    suspend fun epgCandidates(sourceId: Long): List<EpgCandidateRow>

    @Query("UPDATE channels SET epgChannelId = NULL WHERE sourceId = :sourceId")
    suspend fun clearEpgLinks(sourceId: Long)

    @Query("UPDATE channels SET epgChannelId = :epgChannelId WHERE id = :id")
    suspend fun setEpgChannel(
        id: Long,
        epgChannelId: Long?,
    )
}

@Dao
interface GroupDao {
    @Query("SELECT sourceId FROM groups WHERE title = :title")
    suspend fun sourcesWithGroup(title: String): List<Long>

    @Query("SELECT title FROM groups WHERE sourceId = :sourceId AND hidden = 1")
    suspend fun hiddenTitles(sourceId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(groups: List<GroupEntity>)

    @Query("DELETE FROM groups WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: Long)

    @Query(
        """
        SELECT g.sourceId, g.title, g.sortIndex, g.hidden,
               (SELECT COUNT(*) FROM channels c WHERE c.sourceId = g.sourceId AND c.groupTitle = g.title) AS channelCount,
               (SELECT COUNT(*) FROM channels c WHERE c.sourceId = g.sourceId AND c.groupTitle = g.title
                  AND (c.streamUrl LIKE '%/movie/%' OR c.streamUrl LIKE '%/series/%')) AS videoCount
        FROM groups g
        WHERE (:sourceId IS NULL OR g.sourceId = :sourceId)
        ORDER BY g.sourceId, g.sortIndex
        """,
    )
    fun observe(sourceId: Long?): Flow<List<GroupRow>>

    @Query("UPDATE groups SET hidden = :hidden WHERE title = :title AND (:sourceId IS NULL OR sourceId = :sourceId)")
    suspend fun setHidden(
        sourceId: Long?,
        title: String,
        hidden: Boolean,
    )
}

@Dao
abstract class FavoriteDao {
    @Query(
        """
        SELECT c.* FROM favorites f
        JOIN channels c ON c.id = (
            SELECT MIN(id) FROM channels WHERE sourceId = f.sourceId AND stableKey = f.stableKey
        )
        ORDER BY f.position
        """,
    )
    abstract fun observeChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM favorites ORDER BY position")
    abstract fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY position")
    abstract suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT COUNT(*) FROM favorites WHERE sourceId = :sourceId AND stableKey = :stableKey")
    abstract suspend fun count(
        sourceId: Long,
        stableKey: String,
    ): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM favorites")
    abstract suspend fun nextPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE sourceId = :sourceId AND stableKey = :stableKey")
    abstract suspend fun delete(
        sourceId: Long,
        stableKey: String,
    )

    @Query("UPDATE favorites SET position = :position WHERE sourceId = :sourceId AND stableKey = :stableKey")
    abstract suspend fun setPosition(
        sourceId: Long,
        stableKey: String,
        position: Int,
    )

    /** Añade el favorito al final si no estaba. Devuelve `true` si lo añadió. */
    @Transaction
    open suspend fun addIfAbsent(
        sourceId: Long,
        stableKey: String,
    ): Boolean {
        if (count(sourceId, stableKey) > 0) return false
        insert(FavoriteEntity(sourceId, stableKey, nextPosition()))
        return true
    }

    @Transaction
    open suspend fun toggle(
        sourceId: Long,
        stableKey: String,
    ) {
        if (count(sourceId, stableKey) > 0) {
            delete(sourceId, stableKey)
        } else {
            insert(FavoriteEntity(sourceId, stableKey, nextPosition()))
        }
    }

    @Transaction
    open suspend fun reorder(order: List<Pair<Long, String>>) {
        order.forEachIndexed { index, (sourceId, key) -> setPosition(sourceId, key, index) }
    }
}

@Dao
abstract class RecentDao {
    @Query(
        """
        SELECT c.* FROM recents r
        JOIN channels c ON c.id = (
            SELECT MIN(id) FROM channels WHERE sourceId = r.sourceId AND stableKey = r.stableKey
        )
        ORDER BY r.lastPlayedAt DESC
        """,
    )
    abstract fun observeChannels(): Flow<List<ChannelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(recent: RecentEntity)

    @Query(
        """
        DELETE FROM recents WHERE rowid NOT IN (
            SELECT rowid FROM recents ORDER BY lastPlayedAt DESC LIMIT :keep
        )
        """,
    )
    abstract suspend fun trim(keep: Int)

    @Transaction
    open suspend fun record(
        recent: RecentEntity,
        keep: Int,
    ) {
        upsert(recent)
        trim(keep)
    }
}

@Dao
interface EpgDao {
    @Insert
    suspend fun insertChannels(channels: List<EpgChannelEntity>): List<Long>

    @Insert
    suspend fun insertProgrammes(programmes: List<ProgrammeEntity>)

    @Query("SELECT * FROM epg_channels WHERE sourceId = :sourceId")
    suspend fun channelsOf(sourceId: Long): List<EpgChannelEntity>

    /** Borra las filas de las importaciones anteriores; los programas caen en cascada. */
    @Query("DELETE FROM epg_channels WHERE sourceId = :sourceId AND batch != :keepBatch")
    suspend fun deleteOtherBatches(
        sourceId: Long,
        keepBatch: Long,
    )

    @Query("SELECT COALESCE(MAX(batch), 0) FROM epg_channels WHERE sourceId = :sourceId")
    suspend fun lastBatch(sourceId: Long): Long

    @Query("DELETE FROM epg_channels WHERE sourceId = :sourceId AND batch = :batch")
    suspend fun deleteBatch(
        sourceId: Long,
        batch: Long,
    )

    /** Programas que están en el aire en [at] para esos canales de la guía. */
    @Query("SELECT * FROM programmes WHERE epgChannelId IN (:ids) AND start <= :at AND stop > :at")
    suspend fun airing(
        ids: List<Long>,
        at: Long,
    ): List<ProgrammeEntity>

    /** El primer programa que empieza después de [at] en cada uno de esos canales de la guía. */
    @Query(
        """
        SELECT p.* FROM programmes p
        WHERE p.epgChannelId IN (:ids)
          AND p.start = (SELECT MIN(q.start) FROM programmes q WHERE q.epgChannelId = p.epgChannelId AND q.start > :at)
        """,
    )
    suspend fun upcoming(
        ids: List<Long>,
        at: Long,
    ): List<ProgrammeEntity>

    @Query("SELECT * FROM programmes WHERE epgChannelId = :id AND stop > :from AND start < :to ORDER BY start")
    suspend fun between(
        id: Long,
        from: Long,
        to: Long,
    ): List<ProgrammeEntity>

    /** Cambia cada vez que se añaden programas; sirve para volver a consultar tras una importación. */
    @Query("SELECT MAX(id) FROM programmes")
    fun observeVersion(): Flow<Long?>

    @Query(
        "SELECT COUNT(*) FROM programmes p JOIN epg_channels e ON e.id = p.epgChannelId WHERE e.sourceId = :sourceId",
    )
    suspend fun countProgrammes(sourceId: Long): Int
}
