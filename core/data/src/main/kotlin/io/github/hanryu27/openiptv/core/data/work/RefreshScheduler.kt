package io.github.hanryu27.openiptv.core.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Programa el refresco periódico de cada fuente (REQ-SRC-06). */
interface RefreshScheduler {
    /** Programa el refresco de [sourceId] cada [interval]; con [RefreshInterval.OFF] lo cancela. */
    fun schedule(
        sourceId: Long,
        interval: RefreshInterval,
    )

    fun cancel(sourceId: Long)
}

/** Implementación con WorkManager: un trabajo periódico único por fuente, solo con red. */
@Singleton
class WorkRefreshScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : RefreshScheduler {
        private val workManager get() = WorkManager.getInstance(context)

        override fun schedule(
            sourceId: Long,
            interval: RefreshInterval,
        ) {
            if (interval == RefreshInterval.OFF) {
                cancel(sourceId)
                return
            }
            val request =
                PeriodicWorkRequestBuilder<SourceRefreshWorker>(interval.hours.toLong(), TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(workDataOf(SourceRefreshWorker.KEY_SOURCE_ID to sourceId))
                    .build()
            workManager.enqueueUniquePeriodicWork(workName(sourceId), ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        override fun cancel(sourceId: Long) {
            workManager.cancelUniqueWork(workName(sourceId))
        }

        private fun workName(sourceId: Long) = "refresh-source-$sourceId"
    }

@HiltWorker
class SourceRefreshWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val sources: DefaultSourceRepository,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val sourceId = inputData.getLong(KEY_SOURCE_ID, -1)
            if (sourceId < 0) return Result.failure()
            // El importador guarda el error en la fuente; el siguiente periodo volverá a intentarlo.
            sources.refresh(sourceId)
            return Result.success()
        }

        companion object {
            const val KEY_SOURCE_ID = "source_id"
        }
    }
