package io.github.hanryu27.openiptv.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * La clave estable de los canales cambió (ahora incluye el nombre, ver `stableKeyOf`), así que las claves
 * guardadas dejan de valer. Los canales se pueden volver a descargar de sus listas; los favoritos y los
 * recientes, que apuntaban a las claves antiguas, se descartan. Los grupos se conservan, con los que el usuario
 * ocultó. Sin fecha de refresco, la app vuelve a importar cada fuente al arrancar (`refreshPending`).
 */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DELETE FROM favorites")
            db.execSQL("DELETE FROM recents")
            db.execSQL("DELETE FROM channels")
            db.execSQL("UPDATE sources SET lastRefreshAt = NULL, lastError = NULL")
        }
    }

/**
 * Añade las cuentas Xtream (columnas nuevas de `sources`) y la guía de programación (`epg_channels`, `programmes` y
 * el emparejamiento en `channels`). No borra nada; las fuentes existentes siguen siendo M3U.
 */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            listOf(
                "username TEXT",
                "credentialRef TEXT",
                "outputFormat TEXT NOT NULL DEFAULT 'm3u8'",
                "accountStatus TEXT",
                "accountExpiresAt INTEGER",
                "accountTrial INTEGER NOT NULL DEFAULT 0",
                "accountMaxConnections INTEGER",
                "accountFormats TEXT",
                "epgUrl TEXT",
                "detectedEpgUrls TEXT",
                "epgRefreshedAt INTEGER",
                "epgError TEXT",
            ).forEach { db.execSQL("ALTER TABLE sources ADD COLUMN $it") }
            db.execSQL("ALTER TABLE channels ADD COLUMN epgChannelId INTEGER")
            db.execSQL("ALTER TABLE channels ADD COLUMN epgShiftMinutes INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `epg_channels` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`sourceId` INTEGER NOT NULL, `xmltvId` TEXT NOT NULL, `displayName` TEXT NOT NULL, " +
                    "`iconUrl` TEXT, `batch` INTEGER NOT NULL, FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_epg_channels_sourceId_batch` " +
                    "ON `epg_channels` (`sourceId`, `batch`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `programmes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`epgChannelId` INTEGER NOT NULL, `start` INTEGER NOT NULL, `stop` INTEGER NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT, `category` TEXT, " +
                    "FOREIGN KEY(`epgChannelId`) REFERENCES `epg_channels`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_programmes_epgChannelId_start` " +
                    "ON `programmes` (`epgChannelId`, `start`)",
            )
        }
    }

/** Guarda la zona horaria del servidor Xtream, que hace falta para el catch-up (F4c). No borra nada. */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE sources ADD COLUMN accountTimezone TEXT")
        }
    }
