package io.github.hanryu27.openiptv.core.data.importer

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.data.db.ChannelEntity
import io.github.hanryu27.openiptv.core.data.db.GroupEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toHeadersJson
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.network.PlaylistOpener
import io.github.hanryu27.openiptv.core.model.HEADER_REFERER
import io.github.hanryu27.openiptv.core.model.HEADER_USER_AGENT
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import io.github.hanryu27.openiptv.core.model.stableKeyOf
import io.github.hanryu27.openiptv.core.parser.m3u.M3uEntry
import io.github.hanryu27.openiptv.core.parser.m3u.M3uParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Descarga una lista, la parsea y sustituye los canales de su fuente (REQ-SRC-01, 02, 04, 08). */
@Singleton
class PlaylistImporter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: OpenIptvDatabase,
        private val opener: PlaylistOpener,
    ) {
        private val locks = ConcurrentHashMap<Long, Mutex>()
        private val parser = M3uParser()

        /**
         * Importa la fuente [sourceId] y guarda el resultado (fecha o error) en la propia fuente. Si falla, los
         * canales anteriores se conservan. Dos importaciones de la misma fuente se serializan.
         */
        @Suppress("TooGenericExceptionCaught") // Cualquier fallo debe quedar anotado en la fuente.
        suspend fun import(sourceId: Long): Result<Int> =
            locks.getOrPut(sourceId) { Mutex() }.withLock {
                val source =
                    database.sourceDao().get(sourceId)?.toModel()
                        ?: return@withLock Result.failure(ImportException(ImportError.Unknown))
                try {
                    val count = importInto(source)
                    database.sourceDao().setRefreshResult(sourceId, System.currentTimeMillis(), null)
                    Result.success(count)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val error = (e as? ImportException)?.error ?: ImportError.Unknown
                    database.sourceDao().setError(sourceId, error.encode())
                    Result.failure(ImportException(error, e))
                }
            }

        private suspend fun importInto(source: Source): Int {
            val file = File.createTempFile("import-${source.id}-", ".m3u", context.cacheDir)
            try {
                val bytes = download(source, file)
                return withContext(Dispatchers.IO) { parseInto(source, file, bytes) }
            } finally {
                file.delete()
            }
        }

        private suspend fun download(
            source: Source,
            target: File,
        ): Long =
            withContext(Dispatchers.IO) {
                try {
                    opener.open(source).use { input -> target.outputStream().use { input.copyTo(it) } }
                } catch (e: IOException) {
                    throw ImportException(ImportError.Unreachable, e)
                }
            }

        private suspend fun parseInto(
            source: Source,
            file: File,
            bytes: Long,
        ): Int =
            file.inputStream().buffered().use { input ->
                val playlist =
                    parser.parse(
                        input,
                        streamUrl =
                            source.location.takeIf {
                                source.type ==
                                    SourceType.M3U_URL
                            },
                    )
                val entries = playlist.entries.iterator()
                if (!entries.hasNext()) {
                    val empty = bytes == 0L || playlist.hasHeader
                    throw ImportException(if (empty) ImportError.Empty else ImportError.NotPlaylist)
                }
                store(source, entries)
            }

        private suspend fun store(
            source: Source,
            entries: Iterator<M3uEntry>,
        ): Int {
            var total = 0
            database.withTransaction {
                val hidden = database.groupDao().hiddenTitles(source.id).toSet()
                database.channelDao().deleteBySource(source.id)
                database.groupDao().deleteBySource(source.id)

                val groups = LinkedHashMap<String, Int>()
                val batch = ArrayList<ChannelEntity>(BATCH_SIZE)
                while (entries.hasNext()) {
                    val entry = entries.next()
                    val group = entry.groupTitle ?: NO_GROUP
                    groups.getOrPut(group) { groups.size }
                    batch += entry.toEntity(source, sortIndex = total, group = group)
                    total++
                    if (batch.size == BATCH_SIZE) {
                        database.channelDao().insertAll(batch)
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) database.channelDao().insertAll(batch)
                database.groupDao().insertAll(
                    groups.map { (title, index) -> GroupEntity(source.id, title, index, hidden = title in hidden) },
                )
            }
            return total
        }

        private fun M3uEntry.toEntity(
            source: Source,
            sortIndex: Int,
            group: String,
        ): ChannelEntity {
            val headers =
                buildMap {
                    userAgent?.let { put(HEADER_USER_AGENT, it) }
                    referrer?.let { put(HEADER_REFERER, it) }
                }
            return ChannelEntity(
                sourceId = source.id,
                streamUrl = url,
                name = name,
                searchName = name.normalizeForSearch(),
                number = channelNumber,
                tvgId = tvgId,
                tvgName = tvgName,
                logoUrl = logoUrl,
                groupTitle = group,
                sortIndex = sortIndex,
                catchupType = catchup,
                catchupDays = catchupDays,
                catchupSource = catchupSource,
                headersJson = headers.toHeadersJson(),
                stableKey = stableKeyOf(tvgId, name, url),
            )
        }

        private companion object {
            const val BATCH_SIZE = 1_000
        }
    }
