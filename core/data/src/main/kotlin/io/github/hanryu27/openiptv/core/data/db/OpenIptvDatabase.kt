package io.github.hanryu27.openiptv.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SourceEntity::class,
        ChannelEntity::class,
        ChannelFtsEntity::class,
        GroupEntity::class,
        FavoriteEntity::class,
        RecentEntity::class,
        EpgChannelEntity::class,
        ProgrammeEntity::class,
    ],
    version = 3,
)
abstract class OpenIptvDatabase : RoomDatabase() {
    abstract fun sourceDao(): SourceDao

    abstract fun channelDao(): ChannelDao

    abstract fun groupDao(): GroupDao

    abstract fun favoriteDao(): FavoriteDao

    abstract fun recentDao(): RecentDao

    abstract fun epgDao(): EpgDao

    companion object {
        const val NAME = "openiptv.db"
    }
}
