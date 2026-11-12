package io.github.hanryu27.openiptv.core.data.backup

import io.github.hanryu27.openiptv.core.data.db.GroupEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.domain.repository.BackupRepository
import io.github.hanryu27.openiptv.core.model.BackupError
import io.github.hanryu27.openiptv.core.model.BackupException
import io.github.hanryu27.openiptv.core.model.BackupSummary
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copia de seguridad de fuentes, favoritos y ajustes en un fichero JSON (REQ-NF-06).
 *
 * El fichero lleva las URLs de las listas tal como están (pueden incluir usuario y contraseña) pero nunca las
 * contraseñas de las cuentas Xtream (D30): al importar hay que volver a escribirlas. Los canales no se copian; se
 * vuelven a descargar de cada fuente.
 */
@Singleton
class DefaultBackupRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val sources: DefaultSourceRepository,
        private val settings: DefaultSettingsRepository,
    ) : BackupRepository {
        private val json =
            Json {
                prettyPrint = true
                ignoreUnknownKeys = true
                coerceInputValues = true
                encodeDefaults = true
            }

        override suspend fun export(
            out: OutputStream,
            now: Long,
        ) {
            val entities = database.sourceDao().getAll()
            val indexById = entities.withIndex().associate { (index, entity) -> entity.id to index }
            val file =
                BackupFile(
                    exportedAt = now,
                    sources =
                        entities.map { entity ->
                            BackupSource(
                                type = entity.type,
                                name = entity.name,
                                location = entity.location,
                                userAgent = entity.userAgent,
                                referer = entity.referer,
                                refreshIntervalHours = entity.refreshIntervalHours,
                                username = entity.username,
                                outputFormat = entity.outputFormat,
                                epgUrl = entity.epgUrl,
                                hiddenGroups = database.groupDao().hiddenTitles(entity.id),
                            )
                        },
                    favorites =
                        database.favoriteDao().getAll().mapNotNull { favorite ->
                            indexById[favorite.sourceId]?.let { BackupFavorite(it, favorite.stableKey) }
                        },
                    settings =
                        BackupSettings(
                            activeSource = settings.activeSourceId.first()?.let(indexById::get),
                            audioOnlyByDefault = settings.audioOnlyByDefault.first(),
                        ),
                )
            out.write(json.encodeToString(BackupFile.serializer(), file).toByteArray(Charsets.UTF_8))
            out.flush()
        }

        /**
         * Lee una copia y la **añade** a lo que ya hay: las fuentes que ya existen (mismo tipo, dirección y usuario) se
         * conservan y las nuevas se crean, sin canales (usar [DefaultSourceRepository.refresh]). Los favoritos que ya
         * estaban no se duplican. Lanza [BackupException] si el fichero no vale.
         */
        override suspend fun import(input: InputStream): BackupSummary {
            val file = parse(input)
            val existing = database.sourceDao().getAll().map { it.toModel() }
            val idByIndex = HashMap<Int, Long>()
            val created = ArrayList<Long>()
            var already = 0
            file.sources.forEachIndexed { index, backup ->
                val type = runCatching { SourceType.valueOf(backup.type) }.getOrNull() ?: return@forEachIndexed
                val match = existing.firstOrNull { it.matches(type, backup) }
                if (match != null) {
                    idByIndex[index] = match.id
                    already++
                } else {
                    val id = sources.add(backup.toDraft(type))
                    idByIndex[index] = id
                    created += id
                    // Los grupos ocultos se anotan ya; la importación de los canales los respeta.
                    if (backup.hiddenGroups.isNotEmpty()) {
                        database.groupDao().insertAll(backup.hiddenGroups.map { GroupEntity(id, it, 0, hidden = true) })
                    }
                }
            }
            var favorites = 0
            for (favorite in file.favorites) {
                val sourceId = idByIndex[favorite.source] ?: continue
                if (database.favoriteDao().addIfAbsent(sourceId, favorite.key)) favorites++
            }
            file.settings.activeSource?.let { index -> idByIndex[index]?.let { settings.setActiveSourceId(it) } }
            settings.setAudioOnlyByDefault(file.settings.audioOnlyByDefault)
            val accounts = created.count { id -> sources.getSource(id)?.type == SourceType.XTREAM }
            return BackupSummary(created.size, already, favorites, created, accounts)
        }

        private fun parse(input: InputStream): BackupFile {
            val file =
                try {
                    json.decodeFromString(BackupFile.serializer(), input.readBytes().toString(Charsets.UTF_8))
                } catch (e: SerializationException) {
                    throw BackupException(BackupError.NOT_A_BACKUP, e)
                } catch (e: IllegalArgumentException) {
                    throw BackupException(BackupError.NOT_A_BACKUP, e)
                }
            if (file.app != BackupFile.APP_ID) throw BackupException(BackupError.NOT_A_BACKUP)
            if (file.version > BackupFile.VERSION) throw BackupException(BackupError.UNSUPPORTED_VERSION)
            return file
        }

        private fun Source.matches(
            type: SourceType,
            backup: BackupSource,
        ) = this.type == type &&
            location.trim() == backup.location.trim() &&
            username.orEmpty() == backup.username.orEmpty()

        private fun BackupSource.toDraft(type: SourceType) =
            SourceDraft(
                type = type,
                name = name,
                location = location,
                userAgent = userAgent,
                referer = referer,
                refreshInterval = RefreshInterval.fromHours(refreshIntervalHours),
                username = username,
                password = null,
                outputFormat = XtreamFormat.fromExtension(outputFormat),
                epgUrl = epgUrl,
            )
    }
