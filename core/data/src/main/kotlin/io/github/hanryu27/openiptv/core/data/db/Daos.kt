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
}

@Dao
interface ChannelDao {
    @Insert
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: Long)

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun get(id: Long): ChannelEntity?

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

    /** Canales de grupos no ocultos. */
    @Query(
        """
        SELECT c.* FROM channels c
        WHERE (:sourceId IS NULL OR c.sourceId = :sourceId)
          AND NOT EXISTS (
            SELECT 1 FROM groups g WHERE g.sourceId = c.sourceId AND g.title = c.groupTitle AND g.hidden = 1
          )
        ORDER BY c.sourceId, c.sortIndex
        """,
    )
    fun observeVisible(sourceId: Long?): Flow<List<ChannelEntity>>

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

    @Query("SELECT COUNT(*) FROM channels WHERE sourceId = :sourceId")
    suspend fun countBySource(sourceId: Long): Int
}

@Dao
interface GroupDao {
    @Query("SELECT title FROM groups WHERE sourceId = :sourceId AND hidden = 1")
    suspend fun hiddenTitles(sourceId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(groups: List<GroupEntity>)

    @Query("DELETE FROM groups WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: Long)

    @Query(
        """
        SELECT g.sourceId, g.title, g.sortIndex, g.hidden,
               (SELECT COUNT(*) FROM channels c WHERE c.sourceId = g.sourceId AND c.groupTitle = g.title) AS channelCount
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
