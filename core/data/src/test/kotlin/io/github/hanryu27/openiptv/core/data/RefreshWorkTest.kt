package io.github.hanryu27.openiptv.core.data

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import io.github.hanryu27.openiptv.core.data.work.EpgImportWorker
import io.github.hanryu27.openiptv.core.data.work.SourceRefreshWorker
import io.github.hanryu27.openiptv.core.data.work.WorkEpgScheduler
import io.github.hanryu27.openiptv.core.data.work.WorkRefreshScheduler
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class RefreshWorkTest {
    private lateinit var context: Context
    private lateinit var env: TestEnv
    private lateinit var scheduler: WorkRefreshScheduler
    private lateinit var workManager: WorkManager

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        workManager = WorkManager.getInstance(context)
        scheduler = WorkRefreshScheduler(context)
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private fun infos(sourceId: Long) = workManager.getWorkInfosForUniqueWork("refresh-source-$sourceId").get()

    @Test
    fun `scheduling creates one periodic job that needs network`() {
        scheduler.schedule(7, RefreshInterval.HOURS_12)

        val info = infos(7).single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertEquals(TimeUnit.HOURS.toMillis(12), info.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun `changing the interval replaces the job and turning it off cancels it`() {
        scheduler.schedule(7, RefreshInterval.HOURS_6)
        scheduler.schedule(7, RefreshInterval.HOURS_24)

        val active = infos(7).filter { !it.state.isFinished }
        assertEquals(TimeUnit.HOURS.toMillis(24), active.single().periodicityInfo?.repeatIntervalMillis)

        scheduler.schedule(7, RefreshInterval.OFF)
        assertTrue(infos(7).all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun `sources are scheduled when added and unscheduled when deleted`() =
        runTest {
            val id = env.addUrlSource(interval = RefreshInterval.HOURS_6)
            assertEquals(RefreshInterval.HOURS_6, env.scheduler.scheduled[id])

            env.sources.delete(id)
            assertNull(env.scheduler.scheduled[id])
        }

    @Test
    fun `rescheduleAll restores the jobs of every source with an interval`() =
        runTest {
            val daily = env.addUrlSource("Daily", RefreshInterval.HOURS_24)
            val manual = env.addUrlSource("Manual", RefreshInterval.OFF)
            env.scheduler.scheduled.clear()

            env.sources.rescheduleAll()

            assertEquals(mapOf(daily to RefreshInterval.HOURS_24), env.scheduler.scheduled)
            assertNull(env.scheduler.scheduled[manual])
        }

    private fun buildWorker(sourceId: Long?): SourceRefreshWorker =
        TestListenableWorkerBuilder<SourceRefreshWorker>(context)
            .setInputData(
                if (sourceId ==
                    null
                ) {
                    workDataOf()
                } else {
                    workDataOf(SourceRefreshWorker.KEY_SOURCE_ID to sourceId)
                },
            ).setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = SourceRefreshWorker(appContext, workerParameters, env.sources)
                },
            ).build()

    @Test
    fun `the worker imports the source and records the refresh time`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply = Reply.Content(playlist(Triple("Canal", "http://h/1", "G")))

            val result = buildWorker(id).doWork()

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(
                1,
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .size,
            )
            assertNotNull(env.sources.getSource(id)?.lastRefreshAt)
        }

    @Test
    fun `a failing refresh keeps the job alive and leaves the error on the source`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply = Reply.Failure(ImportError.Unreachable)

            val result = buildWorker(id).doWork()

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(ImportError.Unreachable, env.sources.getSource(id)?.lastError)
        }

    @Test
    fun `the worker fails without a source id`() =
        runTest {
            assertEquals(ListenableWorker.Result.failure(), buildWorker(null).doWork())
        }

    private fun buildGuideWorker(sourceId: Long?): EpgImportWorker =
        TestListenableWorkerBuilder<EpgImportWorker>(context)
            .setInputData(
                if (sourceId == null) workDataOf() else workDataOf(EpgImportWorker.KEY_SOURCE_ID to sourceId),
            ).setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = EpgImportWorker(appContext, workerParameters, env.epgImporter)
                },
            ).build()

    @Test
    fun `refreshing a source with guide schedules the guide import`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply = Reply.Content("#EXTM3U url-tvg=\"https://e.example/g.xml\"\n#EXTINF:-1,A\nhttp://h/1\n")

            val result = buildWorker(id).doWork()

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf(id), env.guides.enqueued)
        }

    @Test
    fun `the guide scheduler creates one unique job per source that needs network and replaces the old one`() {
        val guides = WorkEpgScheduler(context)

        guides.enqueue(5)
        guides.enqueue(5)

        val infos = workManager.getWorkInfosForUniqueWork("epg-source-5").get()
        val active = infos.filter { !it.state.isFinished }.single()
        assertEquals(NetworkType.CONNECTED, active.constraints.requiredNetworkType)
        assertTrue("epg-import" in active.tags)
    }

    @Test
    fun `the guide scheduler reports which sources are being imported`() =
        runTest {
            val guides = WorkEpgScheduler(context)
            assertTrue(guides.observeBusy().first().isEmpty())

            guides.enqueue(5)
            guides.enqueue(9)

            assertEquals(setOf(5L, 9L), guides.observeBusy().first())
        }

    @Test
    fun `the guide worker imports the guide and records the result`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply =
                Reply.Content(
                    "#EXTM3U url-tvg=\"https://e.example/g.xml\"\n#EXTINF:-1 tvg-id=\"la1.es\",La 1\nhttp://h/1\n",
                )
            env.sources.refresh(id).getOrThrow()
            env.epgOpener.replies["https://e.example/g.xml"] =
                checkNotNull(javaClass.getResourceAsStream("/xmltv/guide.xml")).readBytes()

            val result = buildGuideWorker(id).doWork()

            assertEquals(ListenableWorker.Result.success(), result)
            assertNotNull(env.sources.getSource(id)?.epgRefreshedAt)
            assertEquals(ListenableWorker.Result.failure(), buildGuideWorker(null).doWork())
        }
}
