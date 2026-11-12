package io.github.hanryu27.openiptv.core.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import io.github.hanryu27.openiptv.core.data.backup.DefaultBackupRepository
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.epg.EpgClock
import io.github.hanryu27.openiptv.core.data.epg.EpgImporter
import io.github.hanryu27.openiptv.core.data.epg.EpgLinker
import io.github.hanryu27.openiptv.core.data.importer.ChannelWriter
import io.github.hanryu27.openiptv.core.data.importer.PlaylistImporter
import io.github.hanryu27.openiptv.core.data.importer.XtreamImporter
import io.github.hanryu27.openiptv.core.data.network.EpgOpener
import io.github.hanryu27.openiptv.core.data.network.PlaylistOpener
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.repo.DefaultChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultEpgRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultFavoritesRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultRecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.secret.InMemorySecretStore
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.data.work.EpgScheduler
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** Qué devuelve [FakeOpener] la próxima vez que se le pida una lista. */
sealed interface Reply {
    data class Content(
        val text: String,
    ) : Reply

    data class Failure(
        val error: ImportError,
    ) : Reply
}

class FakeOpener : PlaylistOpener {
    var reply: Reply = Reply.Content("")

    override suspend fun open(source: Source): InputStream =
        when (val current = reply) {
            is Reply.Content -> ByteArrayInputStream(current.text.toByteArray())
            is Reply.Failure -> throw ImportException(current.error)
        }
}

class FakeScheduler : RefreshScheduler {
    val scheduled = mutableMapOf<Long, RefreshInterval>()

    override fun schedule(
        sourceId: Long,
        interval: RefreshInterval,
    ) {
        if (interval == RefreshInterval.OFF) scheduled.remove(sourceId) else scheduled[sourceId] = interval
    }

    override fun cancel(sourceId: Long) {
        scheduled.remove(sourceId)
    }
}

/** Respuestas de la API de Xtream: por acción (`null` = login). Si falta una, la conexión falla. */
class FakeXtreamOpener : XtreamOpener {
    val api = mutableMapOf<String?, String>()
    var guide: String? = null
    val requests = mutableListOf<String?>()
    val params = mutableListOf<Map<String, String>>()
    var failure: ImportError? = null

    override suspend fun api(
        source: Source,
        password: String,
        action: String?,
        params: Map<String, String>,
    ): InputStream {
        requests += action
        this.params += params
        failure?.let { throw ImportException(it) }
        val text = api[action] ?: throw ImportException(ImportError.Unreachable)
        return ByteArrayInputStream(text.toByteArray())
    }

    override suspend fun guide(
        source: Source,
        password: String,
    ): InputStream {
        failure?.let { throw ImportException(it) }
        return ByteArrayInputStream((guide ?: throw ImportException(ImportError.Unreachable)).toByteArray())
    }
}

class FakeEpgScheduler : EpgScheduler {
    val enqueued = mutableListOf<Long>()
    val busy = MutableStateFlow<Set<Long>>(emptySet())

    override fun enqueue(sourceId: Long) {
        enqueued += sourceId
    }

    override fun observeBusy(): Flow<Set<Long>> = busy
}

class FakeClock(
    var millis: Long = DEFAULT_NOW,
) : EpgClock {
    override fun now(): Long = millis

    companion object {
        /** 2026-10-22 12:00:00 UTC. */
        const val DEFAULT_NOW = 1_792_670_400_000L
    }
}

/** Qué devuelve [FakeEpgOpener] para cada URL de guía; las que no están fallan como inaccesibles. */
class FakeEpgOpener : EpgOpener {
    val replies = mutableMapOf<String, ByteArray>()
    val opened = mutableListOf<String>()

    override suspend fun open(
        source: Source,
        url: String,
    ): InputStream {
        opened += url
        return ByteArrayInputStream(replies[url] ?: throw ImportException(ImportError.Unreachable))
    }
}

class TestEnv {
    private val context: Context = RuntimeEnvironment.getApplication()
    val database: OpenIptvDatabase =
        Room.inMemoryDatabaseBuilder(context, OpenIptvDatabase::class.java).allowMainThreadQueries().build()
    val opener = FakeOpener()
    val secrets = InMemorySecretStore()
    val scheduler = FakeScheduler()
    val xtreamOpener = FakeXtreamOpener()
    private val writer = ChannelWriter(database)
    val linker = EpgLinker(database)
    private val xtreamImporter = XtreamImporter(context, database, xtreamOpener, secrets, writer, linker)
    val importer = PlaylistImporter(context, database, opener, writer, xtreamImporter, linker)
    val guides = FakeEpgScheduler()
    val clock = FakeClock()
    val epgOpener = FakeEpgOpener()
    val epgImporter = EpgImporter(context, database, epgOpener, xtreamOpener, secrets, linker, clock)
    val epg = DefaultEpgRepository(database, clock)
    val settings =
        DefaultSettingsRepository(
            PreferenceDataStoreFactory.create {
                File.createTempFile("settings", ".preferences_pb", context.cacheDir).also { it.delete() }
            },
        )
    val backup get() = DefaultBackupRepository(database, sources, settings)
    val sources = DefaultSourceRepository(database, importer, scheduler, context.contentResolver, secrets, guides)
    val channels = DefaultChannelRepository(database)
    val favorites = DefaultFavoritesRepository(database)
    val recents = DefaultRecentsRepository(database)

    suspend fun addUrlSource(
        name: String = "Test",
        interval: RefreshInterval = RefreshInterval.OFF,
    ): Long =
        sources.add(SourceDraft(SourceType.M3U_URL, name, "https://example.com/list.m3u", refreshInterval = interval))

    fun close() = database.close()
}

fun playlist(vararg entries: Triple<String, String, String?>): String =
    buildString {
        append("#EXTM3U\n")
        for ((name, url, group) in entries) {
            append("#EXTINF:-1")
            if (group != null) append(" group-title=\"$group\"")
            append(",$name\n$url\n")
        }
    }
