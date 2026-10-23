package io.github.hanryu27.openiptv.core.data.repo

import android.content.ContentResolver
import android.content.Intent
import androidx.core.net.toUri
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toEntity
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.importer.PlaylistImporter
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SourceRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val importer: PlaylistImporter,
        private val scheduler: RefreshScheduler,
        private val contentResolver: ContentResolver,
    ) {
        private val dao get() = database.sourceDao()

        fun observeSources(): Flow<List<Source>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

        suspend fun getSource(id: Long): Source? = dao.get(id)?.toModel()

        /** Guarda la fuente y programa su refresco; no descarga la lista (usar [refresh]). */
        suspend fun add(draft: SourceDraft): Long {
            if (draft.type == SourceType.M3U_FILE) keepAccess(draft.location)
            val id = dao.insert(draft.toEntity())
            scheduler.schedule(id, draft.refreshInterval)
            return id
        }

        suspend fun update(
            id: Long,
            draft: SourceDraft,
        ) {
            val current = dao.get(id) ?: return
            dao.update(draft.toEntity(id).copy(lastRefreshAt = current.lastRefreshAt, lastError = current.lastError))
            scheduler.schedule(id, draft.refreshInterval)
        }

        /** Borra la fuente; la base de datos elimina en cascada sus canales, grupos, favoritos y recientes. */
        suspend fun delete(id: Long) {
            val entity = dao.get(id) ?: return
            scheduler.cancel(id)
            dao.delete(entity)
            if (entity.type == SourceType.M3U_FILE.name) releaseAccess(entity.location)
        }

        suspend fun refresh(id: Long): Result<Int> = importer.import(id)

        /**
         * Vuelve a programar el refresco de todas las fuentes según su intervalo. Se llama al arrancar la app para
         * recuperar la programación si WorkManager la perdió (restauración de datos, borrado de su base...). Es
         * barato: un trabajo ya programado se actualiza sin reiniciar su cuenta atrás.
         */
        suspend fun rescheduleAll() {
            dao.getAll().forEach { scheduler.schedule(it.id, RefreshInterval.fromHours(it.refreshIntervalHours)) }
        }

        /**
         * Descarga las fuentes que nunca se han importado con éxito (las recién migradas o con la primera descarga
         * fallida). Se llama al arrancar la app.
         */
        suspend fun refreshPending() {
            dao.getAll().filter { it.lastRefreshAt == null }.forEach { importer.import(it.id) }
        }

        private fun keepAccess(uri: String) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        private fun releaseAccess(uri: String) {
            runCatching {
                contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
