package io.github.hanryu27.openiptv.core.data.repo

import android.content.ContentResolver
import android.content.Intent
import androidx.core.net.toUri
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.toEntity
import io.github.hanryu27.openiptv.core.data.db.toModel
import io.github.hanryu27.openiptv.core.data.importer.PlaylistImporter
import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.data.work.EpgScheduler
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.domain.repository.SourceRepository
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultSourceRepository
    @Inject
    constructor(
        private val database: OpenIptvDatabase,
        private val importer: PlaylistImporter,
        private val scheduler: RefreshScheduler,
        private val contentResolver: ContentResolver,
        private val secrets: SecretStore,
        private val guides: EpgScheduler,
    ) : SourceRepository {
        private val dao get() = database.sourceDao()

        override fun observeSources(): Flow<List<Source>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

        override suspend fun getSource(id: Long): Source? = dao.get(id)?.toModel()

        /** Guarda la fuente y programa su refresco; no descarga la lista (usar [refresh]). */
        override suspend fun add(draft: SourceDraft): Long {
            if (draft.type == SourceType.M3U_FILE) keepAccess(draft.location)
            val ref = if (draft.type == SourceType.XTREAM) newCredentialRef() else null
            if (ref != null) draft.password?.let { secrets.put(ref, it) }
            val id = dao.insert(draft.toEntity().copy(credentialRef = ref))
            scheduler.schedule(id, draft.refreshInterval)
            return id
        }

        override suspend fun update(
            id: Long,
            draft: SourceDraft,
        ) {
            val current = dao.get(id) ?: return
            val isXtream = draft.type == SourceType.XTREAM
            val ref = if (isXtream) current.credentialRef ?: newCredentialRef() else null
            if (ref != null) draft.password?.let { secrets.put(ref, it) }
            val edited = draft.toEntity(id).copy(credentialRef = ref)
            val sameAccount =
                !isXtream ||
                    (
                        current.location == edited.location &&
                            current.username == edited.username &&
                            draft.password == null
                    )
            dao.update(
                edited.copy(
                    lastRefreshAt = current.lastRefreshAt,
                    lastError = current.lastError,
                    detectedEpgUrls = current.detectedEpgUrls,
                    epgRefreshedAt = current.epgRefreshedAt,
                    epgError = current.epgError,
                    // Si cambia el servidor o las credenciales, el estado de la cuenta ya no vale.
                    accountStatus = current.accountStatus.takeIf { sameAccount },
                    accountExpiresAt = current.accountExpiresAt.takeIf { sameAccount },
                    accountTrial = current.accountTrial && sameAccount,
                    accountMaxConnections = current.accountMaxConnections.takeIf { sameAccount },
                    accountFormats = current.accountFormats.takeIf { sameAccount },
                    accountTimezone = current.accountTimezone.takeIf { sameAccount },
                ),
            )
            scheduler.schedule(id, draft.refreshInterval)
        }

        /**
         * Borra la fuente; la base de datos elimina en cascada sus canales, grupos, favoritos, recientes y guía, y
         * su contraseña cifrada se descarta.
         */
        override suspend fun delete(id: Long) {
            val entity = dao.get(id) ?: return
            scheduler.cancel(id)
            dao.delete(entity)
            entity.credentialRef?.let(secrets::remove)
            if (entity.type == SourceType.M3U_FILE.name) releaseAccess(entity.location)
        }

        /** `true` si la fuente tiene su contraseña guardada y se puede descifrar. */
        override fun hasPassword(source: Source): Boolean = source.credentialRef?.let(secrets::get) != null

        /**
         * Descarga la lista de la fuente y, si lo consigue y la fuente tiene guía, programa su importación en segundo
         * plano. Una guía que falla no hace fallar la lista.
         */
        override suspend fun refresh(id: Long): Result<Int> {
            val result = importer.import(id)
            if (result.isSuccess) refreshGuide(id)
            return result
        }

        /** Importa la guía de la fuente en segundo plano, si tiene alguna (botón «Actualizar guía»). */
        override suspend fun refreshGuide(id: Long) {
            if (dao.get(id)?.toModel()?.hasEpg == true) guides.enqueue(id)
        }

        /** Fuentes cuya guía se está importando. */
        override fun observeGuideBusy(): Flow<Set<Long>> = guides.observeBusy()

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
            dao.getAll().filter { it.lastRefreshAt == null }.forEach { refresh(it.id) }
        }

        private fun newCredentialRef() = "xtream-${UUID.randomUUID()}"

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
