package io.github.hanryu27.openiptv.core.data.importer

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.data.db.AccountUpdate
import io.github.hanryu27.openiptv.core.data.db.ChannelEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.epg.EpgLinker
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.network.importError
import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.XtreamUrls
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import io.github.hanryu27.openiptv.core.model.stableKeyOf
import io.github.hanryu27.openiptv.core.parser.xtream.XtreamAccountInfo
import io.github.hanryu27.openiptv.core.parser.xtream.XtreamLiveStream
import io.github.hanryu27.openiptv.core.parser.xtream.XtreamParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Importa los canales en directo de una cuenta Xtream (REQ-SRC-07, REQ-XT-01). */
@Singleton
class XtreamImporter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: OpenIptvDatabase,
        private val opener: XtreamOpener,
        private val secrets: SecretStore,
        private val writer: ChannelWriter,
        private val linker: EpgLinker,
    ) {
        /**
         * Valida la cuenta con `player_api.php`, guarda su estado y sustituye los canales de [source]. Devuelve el
         * número de canales. Lanza [ImportException] con el motivo; el estado de la cuenta se guarda aunque esté
         * caducada, para mostrarlo.
         */
        suspend fun import(source: Source): Int {
            val password = source.credentialRef?.let(secrets::get) ?: throw ImportException(ImportError.PasswordMissing)
            login(source, password)
            val categories =
                withContext(
                    Dispatchers.IO,
                ) { opener.api(source, password, ACTION_CATEGORIES).use(XtreamParser::parseCategories) }
            val names = categories.associate { it.id to it.name.trim() }
            return download(source, password) { streams ->
                val channels =
                    streams
                        .mapIndexed {
                            index,
                            stream,
                            ->
                            stream.toEntity(source, index, names[stream.categoryId].orEmpty())
                        }.iterator()
                if (!channels.hasNext()) throw ImportException(ImportError.Empty)
                writer
                    .replace(
                        source.id,
                        channels,
                        groupOrder = categories.map { it.name.trim() },
                    ).also { linker.relink(source.id) }
            }
        }

        private suspend fun login(
            source: Source,
            password: String,
        ): XtreamAccountInfo {
            val account =
                withContext(Dispatchers.IO) { opener.api(source, password).use(XtreamParser::parseAccount) }
                    ?: throw ImportException(ImportError.NotXtream)
            if (!account.authenticated) throw ImportException(ImportError.AuthFailed)
            database.sourceDao().setAccount(
                AccountUpdate(
                    id = source.id,
                    accountStatus = account.status.orEmpty(),
                    accountExpiresAt = account.expiresAtEpochSeconds?.let { it * MILLIS },
                    accountTrial = account.isTrial,
                    accountMaxConnections = account.maxConnections,
                    accountFormats = account.allowedFormats.joinToString(","),
                    accountTimezone = account.timezone,
                ),
            )
            if (!account.isActive) throw ImportException(ImportError.AccountInactive(account.status))
            return account
        }

        /**
         * Descarga `get_live_streams` a un fichero temporal y lo recorre desde allí: así la transacción de la base de
         * datos no depende de la velocidad de la red.
         */
        private suspend fun <T> download(
            source: Source,
            password: String,
            consume: suspend (Sequence<XtreamLiveStream>) -> T,
        ): T {
            val file =
                withContext(Dispatchers.IO) { File.createTempFile("xtream-${source.id}-", ".json", context.cacheDir) }
            try {
                withContext(Dispatchers.IO) {
                    try {
                        opener.api(source, password, ACTION_STREAMS).use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        }
                    } catch (e: IOException) {
                        throw ImportException(e.importError(), e)
                    }
                }
                return file.inputStream().use { input -> consume(XtreamParser.parseLiveStreams(input)) }
            } finally {
                file.delete()
            }
        }

        private fun XtreamLiveStream.toEntity(
            source: Source,
            sortIndex: Int,
            group: String,
        ): ChannelEntity {
            val url = XtreamUrls.stub(streamId)
            val tvgId = epgChannelId
            return ChannelEntity(
                sourceId = source.id,
                streamUrl = url,
                name = name,
                searchName = name.normalizeForSearch(),
                number = number,
                tvgId = tvgId,
                logoUrl = iconUrl,
                groupTitle = group.ifEmpty { NO_GROUP },
                sortIndex = sortIndex,
                catchupType = if (hasArchive) CATCHUP_XTREAM else null,
                catchupDays = archiveDays,
                stableKey = stableKeyOf(tvgId, name, url),
            )
        }

        private companion object {
            const val ACTION_CATEGORIES = "get_live_categories"
            const val ACTION_STREAMS = "get_live_streams"
            const val CATCHUP_XTREAM = "xtream"
            const val MILLIS = 1_000L
        }
    }
