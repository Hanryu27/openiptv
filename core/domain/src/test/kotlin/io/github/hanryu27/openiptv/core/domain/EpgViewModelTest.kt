package io.github.hanryu27.openiptv.core.domain

import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideScope
import io.github.hanryu27.openiptv.core.model.BackupError
import io.github.hanryu27.openiptv.core.model.BackupMessage
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EpgViewModelTest {
    private lateinit var env: DomainTestEnv

    private val now get() = env.clock.millis
    private val hour = TimeUnit.HOURS.toMillis(1)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        env = DomainTestEnv()
    }

    @After
    fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    /** Una fuente con «La 1» y «Canal 2» en el grupo «Nacionales»; «La 1» tiene guía. */
    private suspend fun seedWithGuide(): Long {
        val id = env.seed("S", "La 1" to "Nacionales", "Canal 2" to "Nacionales", "Radio" to "Música")
        env.seedGuide(
            id,
            "La 1",
            Triple("Telediario", now - hour / 2, now + hour / 2),
            Triple("Cine", now + hour / 2, now + 2 * hour),
        )
        return id
    }

    @Test
    fun `browse shows now and next only for channels with guide`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.browseViewModel()
            vm.openGroup("Nacionales")

            val map = vm.nowNext.first { it.isNotEmpty() }

            val laUno =
                vm.state.value.groupChannels
                    .first { it.name == "La 1" }
            assertEquals("Telediario", map.getValue(laUno.id).now?.title)
            assertEquals("Cine", map.getValue(laUno.id).next?.title)
            assertEquals(1, map.size, "Canal 2 no tiene guía")
        }

    @Test
    fun `browse now and next also follow the search results`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.browseViewModel()
            vm.onQuery("la 1")

            val map = vm.nowNext.first { it.isNotEmpty() }

            assertEquals(1, map.size)
            assertEquals(
                "La 1",
                vm.state.value.results
                    ?.single()
                    ?.name,
            )
        }

    @Test
    fun `favorites show now and next`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val browse = env.browseViewModel()
            browse.openGroup("Nacionales")
            val laUno =
                browse.state
                    .first { it.groupChannels.isNotEmpty() }
                    .groupChannels
                    .first { it.name == "La 1" }
            browse.toggleFavorite(laUno)
            val favorites = env.favoritesViewModel()

            val map = favorites.nowNext.first { it.isNotEmpty() }

            assertEquals("Telediario", map.getValue(laUno.id).now?.title)
        }

    @Test
    fun `the player exposes the current programme of the channel on air`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.playerViewModel()
            val browse = env.browseViewModel()
            browse.openGroup("Nacionales")
            val channels = browse.state.first { it.groupChannels.isNotEmpty() }.groupChannels
            val laUno = channels.first { it.name == "La 1" }
            val canal2 = channels.first { it.name == "Canal 2" }

            env.playback.state.value = PlaybackState(connected = true, channelId = laUno.id)
            val withGuide = vm.state.first { it.nowNext != null }
            assertEquals("Telediario", withGuide.nowNext?.now?.title)

            env.playback.state.value = PlaybackState(connected = true, channelId = canal2.id)
            val without = vm.state.first { it.channel?.id == canal2.id }
            assertNull(without.nowNext)
        }

    @Test
    fun `the guide starts with the favorites when there are some and otherwise with the first group`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.guideViewModel()

            val first = vm.state.first { it.channels != null && it.scope != null }
            assertEquals(GuideScope.Group("Nacionales"), first.scope)
            assertEquals(listOf("La 1", "Canal 2"), first.channels?.map { it.name })

            val browse = env.browseViewModel()
            browse.openGroup("Nacionales")
            browse.toggleFavorite(
                browse.state
                    .first { it.groupChannels.isNotEmpty() }
                    .groupChannels
                    .first(),
            )
            val second = vm.state.first { it.scope == GuideScope.Favorites && it.channels?.size == 1 }
            assertTrue(second.hasFavorites)
        }

    @Test
    fun `the guide can switch between favorites and groups and hides hidden groups`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.guideViewModel()
            vm.state.first { it.channels != null && it.scope != null }

            vm.select(GuideScope.Group("Música"))
            val music = vm.state.first { it.scope == GuideScope.Group("Música") && it.channels?.size == 1 }
            assertEquals(listOf("Radio"), music.channels?.map { it.name })

            env.channelRepository.setGroupHidden(null, "Música", true)
            val after = vm.state.first { it.groups?.none { group -> group.title == "Música" } == true }
            assertEquals(GuideScope.Group("Nacionales"), after.scope)

            vm.select(GuideScope.Favorites)
            assertEquals(GuideScope.Group("Nacionales"), vm.state.value.scope, "sin favoritos no se puede elegir")
        }

    @Test
    fun `the guide gives the programmes of a channel in a window`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.guideViewModel()
            val channels =
                vm.state
                    .first { it.channels != null }
                    .channels
                    .orEmpty()
            val laUno = channels.first { it.name == "La 1" }
            val canal2 = channels.first { it.name == "Canal 2" }

            val titles = vm.programmes(laUno, now - hour, now + 3 * hour).map { it.title }
            assertEquals(listOf("Telediario", "Cine"), titles)
            assertEquals(listOf("Cine"), vm.programmes(laUno, now + hour, now + 3 * hour).map { it.title })
            assertTrue(vm.programmes(canal2, now - hour, now + 3 * hour).isEmpty())
        }

    @Test
    fun `the guide plays the channel it was asked to with its list as the queue`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.guideViewModel()
            val channels =
                vm.state
                    .first { it.channels != null }
                    .channels
                    .orEmpty()

            vm.play(channels, 1)

            assertEquals(listOf("audioOnly:false", "play:[La 1, Canal 2]:1"), env.playback.calls.takeLast(2))
        }

    @Test
    fun `sources report the guide import in progress and can ask for a new one`() =
        runTest(timeout = 30.seconds) {
            env.opener.content = "#EXTM3U url-tvg=\"https://e.example/g.xml\"\n#EXTINF:-1,A\nhttp://h/1\n"
            val id = env.sourceRepository.add(SourceDraft(SourceType.M3U_URL, "S", "https://example.com/a.m3u"))
            env.sourceRepository.refresh(id).getOrThrow()
            env.guides.enqueued.clear()
            val vm = env.sourcesViewModel()

            assertTrue(
                vm.state
                    .first { it.loaded }
                    .guideBusy
                    .isEmpty(),
            )
            env.guides.busy.value = setOf(id)
            assertEquals(setOf(id), vm.state.first { it.guideBusy.isNotEmpty() }.guideBusy)

            vm.refreshGuide(id)
            withContext(
                Dispatchers.Default,
            ) { withTimeout(10.seconds) { while (env.guides.enqueued.isEmpty()) delay(10) } }
            assertEquals(listOf(id), env.guides.enqueued)
            assertNotNull(
                env.sourceRepository
                    .getSource(id)
                    ?.detectedEpgUrls
                    ?.singleOrNull(),
            )
        }

    @Test
    fun `asking for the guide of a source without one does nothing`() =
        runTest(timeout = 30.seconds) {
            val id = env.seed("Sin guía", "A" to "G")
            env.sourcesViewModel().refreshGuide(id)
            // Da tiempo a que la corrutina consulte la fuente (Room responde en otro hilo).
            withContext(Dispatchers.Default) { delay(300) }

            assertTrue(env.guides.enqueued.isEmpty())
        }

    @Test
    fun `sources export a backup and import it back reporting what happened`() =
        runTest(timeout = 30.seconds) {
            env.opener.content = "#EXTM3U\n#EXTINF:-1,A\nhttp://h/1\n"
            env.sourceRepository.add(SourceDraft(SourceType.M3U_URL, "S", "https://example.com/a.m3u"))
            val vm = env.sourcesViewModel()
            val out = java.io.ByteArrayOutputStream()

            vm.exportBackup { out }
            assertEquals(BackupMessage.Exported, vm.state.first { it.backupMessage != null }.backupMessage)
            assertTrue(out.toString().contains("\"openiptv\""))
            vm.dismissBackupMessage()
            assertNull(vm.state.first { it.backupMessage == null && !it.backupBusy }.backupMessage)

            // Importar lo mismo no añade nada, y un fichero que no es una copia se explica.
            vm.importBackup { java.io.ByteArrayInputStream(out.toByteArray()) }
            val imported = vm.state.first { it.backupMessage != null }.backupMessage as BackupMessage.Imported
            assertEquals(0, imported.summary.sourcesAdded)
            assertEquals(1, imported.summary.sourcesAlreadyThere)
            vm.dismissBackupMessage()
            vm.importBackup { java.io.ByteArrayInputStream("nope".toByteArray()) }
            assertEquals(
                BackupMessage.Failed(BackupError.NOT_A_BACKUP),
                vm.state.first { it.backupMessage != null }.backupMessage,
            )
            vm.dismissBackupMessage()
            vm.importBackup { null }
            assertEquals(BackupMessage.Failed(null), vm.state.first { it.backupMessage != null }.backupMessage)
        }

    @Test
    fun `the guide plays a past programme from the start through the catch-up request`() =
        runTest(timeout = 30.seconds) {
            seedWithGuide()
            val vm = env.guideViewModel()
            val channels =
                vm.state
                    .first { it.channels != null }
                    .channels
                    .orEmpty()
            val laUno = channels.first { it.name == "La 1" }
            val past = vm.programmes(laUno, now - hour, now + hour).first()

            vm.playCatchup(laUno, past)

            assertEquals("catchup:${laUno.id}:La 1 · ${past.title}", env.playback.calls.last())
        }
}
