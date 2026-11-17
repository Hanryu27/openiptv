package io.github.hanryu27.openiptv.core.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.data.epg.EpgImporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Programa la importación de la guía de una fuente (REQ-EPG-01). Se hace en segundo plano y solo con red. */
interface EpgScheduler {
    /** Importa la guía de [sourceId] ahora; si ya había una importación en marcha o en espera, la sustituye. */
    fun enqueue(sourceId: Long)

    /** `id` de las fuentes cuya guía se está importando o está esperando red. */
    fun observeBusy(): Flow<Set<Long>>
}

/** Guía apagada (D56): no importa nada y nunca hay importaciones en marcha. */
object DisabledEpgScheduler : EpgScheduler {
    override fun enqueue(sourceId: Long) = Unit

    override fun observeBusy(): Flow<Set<Long>> = flowOf(emptySet())
}

/** Implementación con WorkManager: un trabajo único por fuente. */
@Singleton
class WorkEpgScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : EpgScheduler {
        private val workManager get() = WorkManager.getInstance(context)

        override fun enqueue(sourceId: Long) {
            val request =
                OneTimeWorkRequestBuilder<EpgImportWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(workDataOf(EpgImportWorker.KEY_SOURCE_ID to sourceId))
                    .addTag(TAG)
                    .addTag(sourceTag(sourceId))
                    .build()
            workManager.enqueueUniqueWork("epg-source-$sourceId", ExistingWorkPolicy.REPLACE, request)
        }

        override fun observeBusy(): Flow<Set<Long>> =
            workManager.getWorkInfosByTagFlow(TAG).map { infos ->
                infos
                    .filter { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
                    .flatMap { info ->
                        info.tags.mapNotNull {
                            it.removePrefix(SOURCE_TAG_PREFIX).toLongOrNull().takeIf { _ ->
                                it.startsWith(SOURCE_TAG_PREFIX)
                            }
                        }
                    }.toSet()
            }

        private fun sourceTag(sourceId: Long) = "$SOURCE_TAG_PREFIX$sourceId"

        private companion object {
            const val TAG = "epg-import"
            const val SOURCE_TAG_PREFIX = "epg-source:"
        }
    }

@HiltWorker
class EpgImportWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val importer: EpgImporter,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val sourceId = inputData.getLong(KEY_SOURCE_ID, -1)
            if (sourceId < 0) return Result.failure()
            // El importador anota el error en la fuente; el siguiente refresco o el botón volverán a intentarlo.
            importer.import(sourceId)
            return Result.success()
        }

        companion object {
            const val KEY_SOURCE_ID = "source_id"
        }
    }
