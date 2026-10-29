package io.github.hanryu27.openiptv.core.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import io.github.hanryu27.openiptv.core.data.db.EpgChannelEntity
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_1_2
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_2_3
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_3_4
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.ProgrammeEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Crea una base de datos con el esquema exportado de una versión anterior (`schemas/.../N.json`), le pone datos, y
 * la abre con Room, que aplica las migraciones y comprueba que el resultado coincide con el esquema actual.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun schemaFile(version: Int) =
        File("schemas/${OpenIptvDatabase::class.java.name}/$version.json").also { check(it.exists()) { "missing $it" } }

    private fun createVersion(
        version: Int,
        file: File,
        seed: (SupportSQLiteDatabase) -> Unit,
    ) {
        val schema = JSONObject(schemaFile(version).readText()).getJSONObject("database")
        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(file.absolutePath)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(version) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                val entities = schema.getJSONArray("entities")
                                for (i in 0 until entities.length()) {
                                    val entity = entities.getJSONObject(i)
                                    db.execSQL(
                                        entity
                                            .getString(
                                                "createSql",
                                            ).replace("\${TABLE_NAME}", entity.getString("tableName")),
                                    )
                                    val indices = entity.optJSONArray("indices")
                                    for (j in 0 until (indices?.length() ?: 0)) {
                                        db.execSQL(
                                            indices!!
                                                .getJSONObject(
                                                    j,
                                                ).getString("createSql")
                                                .replace("\${TABLE_NAME}", entity.getString("tableName")),
                                        )
                                    }
                                }
                                val setup = schema.getJSONArray("setupQueries")
                                for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
                            }

                            override fun onUpgrade(
                                db: SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int,
                            ) = Unit
                        },
                    ).build(),
            )
        helper.writableDatabase.use(seed)
        helper.close()
    }

    private fun seedVersion1(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO sources (id, type, name, location, refreshIntervalHours, lastRefreshAt, lastError) " +
                "VALUES (1, 'M3U_URL', 'S', 'https://example.com/a.m3u', 6, 1000, NULL)",
        )
        db.execSQL("INSERT INTO groups (sourceId, title, sortIndex, hidden) VALUES (1, 'Deportes', 0, 1)")
        db.execSQL(
            "INSERT INTO channels (id, sourceId, streamUrl, name, searchName, groupTitle, sortIndex, stableKey) " +
                "VALUES (1, 1, 'http://h/1', 'Eurosport 1 HD', 'eurosport 1 hd', " +
                "'Deportes', 0, 'tvg:eurosport1.es')",
        )
        db.execSQL("INSERT INTO favorites (sourceId, stableKey, position) VALUES (1, 'tvg:eurosport1.es', 0)")
        db.execSQL("INSERT INTO recents (sourceId, stableKey, lastPlayedAt) VALUES (1, 'tvg:eurosport1.es', 5)")
    }

    private fun seedVersion2(db: SupportSQLiteDatabase) {
        seedVersion1(db)
        // Tras la migración 1→2 los canales se han vuelto a importar con la clave nueva.
        db.execSQL("DELETE FROM channels")
        db.execSQL("DELETE FROM favorites")
        db.execSQL("DELETE FROM recents")
        db.execSQL(
            "INSERT INTO channels (id, sourceId, streamUrl, name, searchName, groupTitle, sortIndex, stableKey) " +
                "VALUES (1, 1, 'http://h/1', 'Eurosport 1 HD', 'eurosport 1 hd', 'Deportes', 0, 'tvg:e1|abc')",
        )
        db.execSQL("INSERT INTO favorites (sourceId, stableKey, position) VALUES (1, 'tvg:e1|abc', 0)")
        db.execSQL("INSERT INTO recents (sourceId, stableKey, lastPlayedAt) VALUES (1, 'tvg:e1|abc', 5)")
    }

    private fun open(
        file: File,
        vararg migrations: androidx.room.migration.Migration,
    ) = Room
        .databaseBuilder(context, OpenIptvDatabase::class.java, file.absolutePath)
        .addMigrations(*migrations)
        .allowMainThreadQueries()
        .build()

    @Test
    fun `migrating from 1 to 2 drops stale keys, keeps sources and hidden groups, and marks sources for reimport`() =
        runTest {
            val file = File.createTempFile("migration", ".db", context.cacheDir)
            createVersion(1, file, ::seedVersion1)

            // Room valida el esquema final contra 3.json, así que se aplica la cadena completa.
            val database = open(file, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            try {
                val source = database.sourceDao().get(1)
                assertEquals("S", source?.name)
                assertEquals(6, source?.refreshIntervalHours)
                assertNull(source?.lastRefreshAt, "a source without refresh date is imported again on start")
                assertTrue(database.favoriteDao().getAll().isEmpty())
                assertTrue(database.channelDao().countBySource(1) == 0)
                assertTrue(
                    database
                        .favoriteDao()
                        .observeChannels()
                        .first()
                        .isEmpty(),
                )
                assertEquals(listOf("Deportes"), database.groupDao().hiddenTitles(1))
            } finally {
                database.close()
                file.delete()
            }
        }

    @Test
    fun `migrating from 2 to 3 keeps everything and adds the Xtream and guide columns with defaults`() =
        runTest {
            val file = File.createTempFile("migration", ".db", context.cacheDir)
            createVersion(2, file, ::seedVersion2)

            val database = open(file, MIGRATION_2_3, MIGRATION_3_4)
            try {
                val source = checkNotNull(database.sourceDao().get(1))
                assertEquals("S", source.name)
                assertEquals(1000L, source.lastRefreshAt)
                assertEquals("m3u8", source.outputFormat)
                assertNull(source.username)
                assertNull(source.credentialRef)
                assertNull(source.epgUrl)
                assertEquals(false, source.accountTrial)

                val channel = checkNotNull(database.channelDao().get(1))
                assertEquals("tvg:e1|abc", channel.stableKey)
                assertNull(channel.epgChannelId)
                assertEquals(0, channel.epgShiftMinutes)

                assertEquals(1, database.favoriteDao().getAll().size)
                assertEquals(listOf("Deportes"), database.groupDao().hiddenTitles(1))

                // Las tablas nuevas existen y funcionan.
                val epgId =
                    database
                        .epgDao()
                        .insertChannels(
                            listOf(EpgChannelEntity(sourceId = 1, xmltvId = "e1", displayName = "E", batch = 1)),
                        ).single()
                database.epgDao().insertProgrammes(
                    listOf(ProgrammeEntity(epgChannelId = epgId, start = 0, stop = 10, title = "T")),
                )
                assertEquals(1, database.epgDao().countProgrammes(1))
            } finally {
                database.close()
                file.delete()
            }
        }

    @Test
    fun `migrating from 3 to 4 keeps the data and adds the server time zone`() =
        runTest {
            val file = File.createTempFile("migration", ".db", context.cacheDir)
            createVersion(3, file) { db ->
                seedVersion2(db)
                db.execSQL("UPDATE sources SET accountStatus = 'Active', accountMaxConnections = 2 WHERE id = 1")
            }

            val database = open(file, MIGRATION_3_4)
            try {
                val source = checkNotNull(database.sourceDao().get(1))
                assertEquals("S", source.name)
                assertEquals("Active", source.accountStatus)
                assertEquals(2, source.accountMaxConnections)
                assertNull(source.accountTimezone)
                assertEquals(1, database.favoriteDao().getAll().size)
            } finally {
                database.close()
                file.delete()
            }
        }
}
