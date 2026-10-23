package io.github.hanryu27.openiptv.core.data

import android.content.Context
import androidx.room.Room
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.importer.ChannelWriter
import io.github.hanryu27.openiptv.core.data.importer.PlaylistImporter
import io.github.hanryu27.openiptv.core.data.importer.XtreamImporter
import io.github.hanryu27.openiptv.core.data.network.PlaylistOpener
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.repo.ChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.FavoritesRepository
import io.github.hanryu27.openiptv.core.data.repo.RecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.SourceRepository
import io.github.hanryu27.openiptv.core.data.secret.InMemorySecretStore
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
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
    var failure: ImportError? = null

    override suspend fun api(
        source: Source,
        password: String,
        action: String?,
    ): InputStream {
        requests += action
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

class TestEnv {
    private val context: Context = RuntimeEnvironment.getApplication()
    val database: OpenIptvDatabase =
        Room.inMemoryDatabaseBuilder(context, OpenIptvDatabase::class.java).allowMainThreadQueries().build()
    val opener = FakeOpener()
    val secrets = InMemorySecretStore()
    val scheduler = FakeScheduler()
    val xtreamOpener = FakeXtreamOpener()
    private val writer = ChannelWriter(database)
    private val xtreamImporter = XtreamImporter(context, database, xtreamOpener, secrets, writer)
    val importer = PlaylistImporter(context, database, opener, writer, xtreamImporter)
    val sources = SourceRepository(database, importer, scheduler, context.contentResolver, secrets)
    val channels = ChannelRepository(database)
    val favorites = FavoritesRepository(database)
    val recents = RecentsRepository(database)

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
