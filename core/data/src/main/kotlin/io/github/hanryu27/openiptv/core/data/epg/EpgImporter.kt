package io.github.hanryu27.openiptv.core.data.epg

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.data.db.EpgChannelEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.ProgrammeEntity
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.network.EpgOpener
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.network.importError
import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.parser.xmltv.TimeWindow
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlTvChannel
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlTvItem
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlTvParser
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlTvProgramme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParserException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Descarga la guía XMLTV de una fuente, la lee en streaming y la guarda (REQ-EPG-01, 02, 03, 07).
 *
 * La importación nueva se escribe sin tocar la anterior (cada una lleva su `batch`) y solo al terminar se borra la
 * vieja y se emparejan los canales; si falla o se cancela, se descarta lo escrito y se conserva la guía anterior.
 */
@Singleton
class EpgImporter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: OpenIptvDatabase,
        private val opener: EpgOpener,
        private val xtream: XtreamOpener,
        private val secrets: SecretStore,
        private val linker: EpgLinker,
        private val clock: EpgClock,
    ) {
        private val locks = ConcurrentHashMap<Long, Mutex>()

        /**
         * Importa la guía de [sourceId] y anota el resultado (fecha o error) en la fuente. Devuelve el número de
         * programas guardados; una fuente sin guía da 0 sin tocar nada.
         */
        @Suppress("TooGenericExceptionCaught") // Cualquier fallo debe quedar anotado en la fuente.
        suspend fun import(sourceId: Long): Result<Int> =
            locks.getOrPut(sourceId) { Mutex() }.withLock {
                val source =
                    database.sourceDao().get(sourceId)?.toModel()
                        ?: return@withLock Result.failure(ImportException(ImportError.Unknown))
                if (!source.hasEpg) return@withLock Result.success(0)
                // Un número de lote siempre mayor que el del anterior, aunque el reloj retroceda o se repita.
                val batch = maxOf(clock.now(), database.epgDao().lastBatch(sourceId) + 1)
                try {
                    val count = importInto(source, batch)
                    database.epgDao().deleteOtherBatches(sourceId, batch)
                    linker.relink(sourceId)
                    database.sourceDao().setEpgRefreshed(sourceId, clock.now())
                    Result.success(count)
                } catch (e: CancellationException) {
                    withContext(NonCancellable) { database.epgDao().deleteBatch(sourceId, batch) }
                    throw e
                } catch (e: Exception) {
                    database.epgDao().deleteBatch(sourceId, batch)
                    val error = (e as? ImportException)?.error ?: ImportError.Unknown
                    database.sourceDao().setEpgError(sourceId, error.encode())
                    Result.failure(ImportException(error, e))
                }
            }

        private suspend fun importInto(
            source: Source,
            batch: Long,
        ): Int {
            val now = clock.now()
            val sink =
                ProgrammeSink(
                    database = database,
                    sourceId = source.id,
                    batch = batch,
                    matcher = EpgMatcher(database.channelDao().epgCandidates(source.id)),
                    window =
                        TimeWindow(
                            now - TimeUnit.DAYS.toMillis(DAYS_BEFORE),
                            now + TimeUnit.DAYS.toMillis(DAYS_AFTER),
                        ),
                )
            var firstError: ImportException? = null
            var succeeded = false
            for (url in urlsOf(source)) {
                try {
                    importUrl(source, url, sink)
                    succeeded = true
                } catch (e: ImportException) {
                    // Con varias guías, una caída no impide usar las demás; solo falla si fallan todas.
                    if (firstError == null) firstError = e
                }
            }
            if (!succeeded) throw firstError ?: ImportException(ImportError.Unknown)
            return sink.finish()
        }

        private suspend fun importUrl(
            source: Source,
            url: String?,
            sink: ProgrammeSink,
        ) {
            val file = File.createTempFile("epg-${source.id}-", ".xml", context.cacheDir)
            try {
                download(source, url, file)
                withContext(Dispatchers.IO) { parse(file, sink) }
            } finally {
                file.delete()
            }
        }

        /** `null` en la lista significa «la de la cuenta Xtream» (`xmltv.php`). */
        private fun urlsOf(source: Source): List<String?> =
            if (source.type == SourceType.XTREAM) {
                listOf(null)
            } else {
                source.epgUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?: source.detectedEpgUrls
            }

        private suspend fun download(
            source: Source,
            url: String?,
            target: File,
        ) {
            try {
                withContext(Dispatchers.IO) {
                    val input =
                        if (url == null) {
                            val password =
                                source.credentialRef?.let(secrets::get)
                                    ?: throw ImportException(ImportError.PasswordMissing)
                            xtream.guide(source, password)
                        } else {
                            opener.open(source, url)
                        }
                    input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
                }
            } catch (e: IOException) {
                throw ImportException(e.importError(), e)
            }
        }

        private suspend fun parse(
            file: File,
            sink: ProgrammeSink,
        ) {
            try {
                file.inputStream().buffered().use { raw -> readItems(raw, sink) }
            } catch (e: XmlPullParserException) {
                throw ImportException(ImportError.NotGuide, e)
            }
            if (!sink.sawAnything) throw ImportException(ImportError.NotGuide)
        }

        private suspend fun readItems(
            raw: InputStream,
            sink: ProgrammeSink,
        ) {
            val reader = AndroidXmlReader(XmlTvParser.openMaybeGzip(raw))
            for (item in XmlTvParser.parse(reader, sink.window)) {
                coroutineContext.ensureActive()
                sink.accept(item)
            }
        }

        private companion object {
            const val DAYS_BEFORE = 1L
            const val DAYS_AFTER = 7L
        }
    }

/** Recibe lo que sale del parser y lo guarda por lotes. */
private class ProgrammeSink(
    private val database: OpenIptvDatabase,
    private val sourceId: Long,
    private val batch: Long,
    private val matcher: EpgMatcher,
    val window: TimeWindow,
) {
    /** Canales de la guía ya guardados: `id` del XMLTV → `id` de la base de datos. */
    private val stored = HashMap<String, Long>()
    private val pendingChannels = LinkedHashMap<String, XmlTvChannel>()
    private val programmes = ArrayList<XmlTvProgramme>(BATCH_SIZE)
    private var total = 0

    /** `true` si el fichero tenía algún `<channel>` o `<programme>`: si no, no era una guía. */
    var sawAnything = false
        private set

    suspend fun accept(item: XmlTvItem) {
        when (item) {
            is XmlTvChannel -> add(item)
            is XmlTvProgramme -> add(item)
        }
    }

    private fun add(channel: XmlTvChannel) {
        sawAnything = true
        if (channel.id in stored || channel.id in pendingChannels) return
        if (matcher.wants(channel.id, channel.displayNames)) pendingChannels[channel.id] = channel
    }

    private suspend fun add(programme: XmlTvProgramme) {
        sawAnything = true
        if (programme.channelId !in stored && programme.channelId !in pendingChannels) return
        programmes += programme
        if (programmes.size >= BATCH_SIZE) flush()
    }

    /** Guarda lo que quede pendiente y devuelve cuántos programas se han guardado en total. */
    suspend fun finish(): Int {
        flush()
        return total
    }

    private suspend fun flush() {
        if (programmes.isEmpty() && pendingChannels.isEmpty()) return
        database.withTransaction {
            if (pendingChannels.isNotEmpty()) {
                val channels = pendingChannels.values.toList()
                val ids =
                    database.epgDao().insertChannels(
                        channels.map {
                            EpgChannelEntity(
                                sourceId = sourceId,
                                xmltvId = it.id,
                                displayName = it.displayNames.joinToString(NAME_SEPARATOR).ifEmpty { it.id },
                                iconUrl = it.iconUrl,
                                batch = batch,
                            )
                        },
                    )
                channels.forEachIndexed { index, channel -> stored[channel.id] = ids[index] }
                pendingChannels.clear()
            }
            val rows =
                programmes.mapNotNull { p ->
                    stored[p.channelId]?.let {
                        ProgrammeEntity(
                            epgChannelId = it,
                            start = p.startMillis,
                            stop = p.stopMillis,
                            title = p.title,
                            description = p.description,
                            category = p.category,
                        )
                    }
                }
            database.epgDao().insertProgrammes(rows)
            total += rows.size
        }
        programmes.clear()
    }

    private companion object {
        const val BATCH_SIZE = 1_000
    }
}
