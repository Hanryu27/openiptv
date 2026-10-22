package io.github.hanryu27.openiptv.core.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_1_2
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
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
 * Crea una base de datos con el esquema exportado de la versión 1 (`schemas/.../1.json`), le pone datos, y la
 * abre con Room, que aplica la migración y comprueba que el resultado coincide con el esquema de la versión 2.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun schemaFile(version: Int) =
        File("schemas/${OpenIptvDatabase::class.java.name}/$version.json").also { check(it.exists()) { "missing $it" } }

    private fun createVersion1(file: File) {
        val schema = JSONObject(schemaFile(1).readText()).getJSONObject("database")
        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(file.absolutePath)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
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
        helper.writableDatabase.use { db ->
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
        helper.close()
    }

    @Test
    fun `migrating from 1 to 2 drops stale keys, keeps sources and hidden groups, and marks sources for reimport`() =
        runTest {
            val file = File.createTempFile("migration", ".db", context.cacheDir)
            createVersion1(file)

            val database =
                Room
                    .databaseBuilder(context, OpenIptvDatabase::class.java, file.absolutePath)
                    .addMigrations(MIGRATION_1_2)
                    .allowMainThreadQueries()
                    .build()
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
}
