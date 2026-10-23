package io.github.hanryu27.openiptv.core.domain

import io.github.hanryu27.openiptv.core.domain.usecase.SourceValidation
import io.github.hanryu27.openiptv.core.domain.viewmodel.BrowseUiState
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.SourceFieldError
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SourceValidationTest {
    @Test
    fun `an empty form reports a name and a url error`() {
        val errors = SourceValidation.validate(SourceType.M3U_URL, "  ", "")

        assertEquals(SourceFieldError.NAME_REQUIRED, errors[SourceValidation.Field.NAME])
        assertEquals(SourceFieldError.URL_REQUIRED, errors[SourceValidation.Field.LOCATION])
    }

    @Test
    fun `only http and https urls with a host are accepted`() {
        fun error(url: String) =
            SourceValidation.validate(SourceType.M3U_URL, "x", url)[SourceValidation.Field.LOCATION]

        assertNull(error("http://example.com/list.m3u"))
        assertNull(error(" https://example.com:8080/get.php?username=u&password=p "))
        assertEquals(SourceFieldError.URL_INVALID, error("ftp://example.com/list.m3u"))
        assertEquals(SourceFieldError.URL_INVALID, error("example.com/list.m3u"))
        assertEquals(SourceFieldError.URL_INVALID, error("http://"))
        assertEquals(SourceFieldError.URL_INVALID, error("http://exa mple.com"))
    }

    @Test
    fun `a file source needs a chosen file`() {
        assertEquals(
            SourceFieldError.FILE_REQUIRED,
            SourceValidation.validate(SourceType.M3U_FILE, "x", "")[SourceValidation.Field.LOCATION],
        )
        assertTrue(SourceValidation.validate(SourceType.M3U_FILE, "x", "content://doc/1").isEmpty())
    }

    @Test
    fun `an Xtream account needs server, user and password`() {
        val errors = SourceValidation.validate(SourceType.XTREAM, "Cuenta", "example.com", "", "")

        assertEquals(SourceFieldError.URL_INVALID, errors[SourceValidation.Field.LOCATION])
        assertEquals(SourceFieldError.USERNAME_REQUIRED, errors[SourceValidation.Field.USERNAME])
        assertEquals(SourceFieldError.PASSWORD_REQUIRED, errors[SourceValidation.Field.PASSWORD])
        assertTrue(SourceValidation.validate(SourceType.XTREAM, "Cuenta", "http://h:8080", "u", "p").isEmpty())
    }

    @Test
    fun `editing an Xtream account may leave the password empty`() {
        val errors =
            SourceValidation.validate(SourceType.XTREAM, "Cuenta", "http://h:8080", "u", "", passwordRequired = false)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `guide urls are optional but must be valid, one or several`() {
        fun error(epg: String) =
            SourceValidation.validate(
                SourceType.M3U_URL,
                "x",
                "http://h/l.m3u",
                epgUrl = epg,
            )[SourceValidation.Field.EPG_URL]

        assertNull(error(""))
        assertNull(error("https://e.example/epg.xml.gz"))
        assertNull(error("https://e.example/a.xml, http://e.example/b.xml.gz"))
        assertEquals(SourceFieldError.URL_INVALID, error("https://e.example/a.xml, nonsense"))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ViewModelTest {
    private lateinit var env: DomainTestEnv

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

    private suspend fun kotlinx.coroutines.flow.StateFlow<BrowseUiState>.await(predicate: (BrowseUiState) -> Boolean) =
        run { first(predicate) }

    @Test
    fun `browse lists groups, opens one and plays it as a queue`() =
        runTest(timeout = 30.seconds) {
            val id = env.seed("A", "La 1" to "Nacionales", "La 2" to "Nacionales", "Sport" to "Deportes")
            val vm = env.browseViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            val groups =
                vm.state
                    .await { it.groups?.size == 2 }
                    .groups
                    .orEmpty()
            assertEquals(listOf("Nacionales", "Deportes"), groups.map { it.title })

            vm.openGroup("Nacionales")
            val opened = vm.state.await { it.groupChannels.size == 2 }
            assertEquals(listOf("La 1", "La 2"), opened.groupChannels.map { it.name })

            vm.play(opened.groupChannels, 1)
            assertEquals(listOf("play:[La 1, La 2]:1"), env.playback.calls.filter { it.startsWith("play") })
            assertEquals(id, opened.groupChannels.first().sourceId)
        }

    @Test
    fun `browse search ignores accents and clears with an empty query`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "Televisión" to "G", "Radio" to "G")
            val vm = env.browseViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            vm.onQuery("television")
            assertEquals(
                listOf("Televisión"),
                vm.state
                    .await { it.results != null }
                    .results
                    ?.map { it.name },
            )

            vm.onQuery("")
            assertNull(vm.state.await { it.results == null }.results)
        }

    @Test
    fun `browse source filter narrows groups and survives a deleted source`() =
        runTest(timeout = 30.seconds) {
            val a = env.seed("A", "A1" to "GA")
            env.seed("B", "B1" to "GB")
            val vm = env.browseViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            vm.state.await { it.groups?.size == 2 }
            vm.selectSource(a)
            assertEquals(
                listOf("GA"),
                vm.state
                    .await { it.selectedSourceId == a && it.groups?.size == 1 }
                    .groups
                    ?.map { it.title },
            )

            env.deleteUseCase()(a)
            val afterDelete =
                vm.state.await {
                    it.selectedSourceId == null &&
                        it.groups?.map { g -> g.title } == listOf("GB")
                }
            assertEquals(1, afterDelete.sources.size)
        }

    @Test
    fun `hiding a group removes it from the default listing but keeps it manageable`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "A1" to "G1", "A2" to "G2")
            val vm = env.browseViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            val group =
                vm.state
                    .await { it.groups?.size == 2 }
                    .groups
                    .orEmpty()
                    .first()
            vm.setGroupHidden(group, true)

            val hidden = vm.state.await { state -> state.groups?.any { it.hidden } == true }
            assertEquals(listOf(group.title), hidden.groups?.filter { it.hidden }?.map { it.title })
        }

    @Test
    fun `favorites can be toggled from browse and reordered`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "One" to "G", "Two" to "G", "Three" to "G")
            val browse = env.browseViewModel()
            browse.state.onEach {}.launchIn(backgroundScope)
            browse.openGroup("G")
            val channels = browse.state.await { it.groupChannels.size == 3 }.groupChannels
            channels.forEach { browse.toggleFavorite(it) }

            val favorites = env.favoritesViewModel()
            favorites.state.onEach {}.launchIn(backgroundScope)
            assertEquals(
                listOf("One", "Two", "Three"),
                run { favorites.state.first { it.channels?.size == 3 } }.channels?.map { it.name },
            )

            favorites.move(0, 2)
            assertEquals(
                listOf("Two", "Three", "One"),
                run { favorites.state.first { it.channels?.firstOrNull()?.name == "Two" } }.channels?.map { it.name },
            )
            favorites.move(5, 0)
            favorites.move(1, 1)
            favorites.play(1)
            assertEquals("play:[Two, Three, One]:1", env.playback.calls.last { it.startsWith("play") })
        }

    @Test
    fun `player asks for confirmation the first time audio only is enabled`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "Canal" to "G")
            val vm = env.playerViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            vm.toggleAudioOnly()
            assertTrue(run { vm.state.first { it.showDataWarning } }.showDataWarning)
            assertFalse(env.playback.calls.contains("audioOnly:true"), "must wait for the confirmation")

            vm.confirmDataWarning()
            assertTrue(run { vm.state.first { it.playback.audioOnly } }.playback.audioOnly)
            assertFalse(vm.state.value.showDataWarning)
            // DataStore writes happen on another thread: wait for them to land.
            assertTrue(env.settings.audioOnlyByDefault.first { it })
            assertTrue(env.settings.dataWarningShown.first { it })

            // Already warned: turning it off and on again needs no confirmation.
            vm.toggleAudioOnly()
            assertFalse(run { vm.state.first { !it.playback.audioOnly } }.playback.audioOnly)
            vm.toggleAudioOnly()
            assertTrue(run { vm.state.first { it.playback.audioOnly } }.showDataWarning.not())
        }

    @Test
    fun `dismissing the warning leaves audio only off`() =
        runTest(timeout = 30.seconds) {
            val vm = env.playerViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            vm.toggleAudioOnly()
            run { vm.state.first { it.showDataWarning } }
            vm.dismissDataWarning()

            assertFalse(vm.state.value.showDataWarning)
            assertFalse(env.playback.calls.contains("audioOnly:true"))
            assertFalse(env.settings.dataWarningShown.first())
        }

    @Test
    fun `player resolves the current channel, its favorite state and forwards controls`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "Canal Uno" to "G")
            val channel =
                env.channelRepository
                    .observeChannels(null, "G")
                    .first()
                    .single()
            val vm = env.playerViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)

            env.playback.state.value =
                PlaybackState(connected = true, channelId = channel.id, failure = PlaybackFailure.NOT_FOUND)
            val loaded = run { vm.state.first { it.channel != null } }
            assertEquals("Canal Uno", loaded.channel?.name)
            assertEquals(PlaybackFailure.NOT_FOUND, loaded.playback.failure)
            assertFalse(loaded.isFavorite)

            vm.toggleFavorite()
            assertTrue(run { vm.state.first { it.isFavorite } }.isFavorite)

            vm.next()
            vm.previous()
            vm.retry()
            vm.togglePlayPause()
            vm.selectAudioTrack("0:1")
            vm.selectTextTrack(null)
            vm.stop()
            assertEquals(
                listOf("next", "previous", "retry", "toggle", "audio:0:1", "text:null", "stop"),
                env.playback.calls,
            )
        }

    @Test
    fun `player jumps to any channel of the queue and ignores out of range indexes`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "Uno" to "G", "Dos" to "G", "Tres" to "G")
            val browse = env.browseViewModel()
            browse.state.onEach {}.launchIn(backgroundScope)
            browse.openGroup("G")
            val channels = run { browse.state.first { it.groupChannels.size == 3 } }.groupChannels
            browse.play(channels, 0)
            val vm = env.playerViewModel()

            assertEquals(listOf("Uno", "Dos", "Tres"), vm.queue.value.map { it.name })
            vm.playQueueIndex(2)
            vm.playQueueIndex(7)
            vm.playQueueIndex(-1)

            assertEquals(
                listOf("play:[Uno, Dos, Tres]:0", "play:[Uno, Dos, Tres]:2"),
                env.playback.calls.filter {
                    it.startsWith("play")
                },
            )
        }

    @Test
    fun `play applies the audio only default before starting`() =
        runTest(timeout = 30.seconds) {
            env.seed("A", "Canal" to "G")
            env.settings.setAudioOnlyByDefault(true)
            val vm = env.browseViewModel()
            vm.state.onEach {}.launchIn(backgroundScope)
            vm.openGroup("G")
            val channels = vm.state.await { it.groupChannels.isNotEmpty() }.groupChannels

            vm.play(channels, 0)

            assertEquals(listOf("audioOnly:true", "play:[Canal]:0"), env.playback.calls)
        }

    @Test
    fun `source editor validates, keeps the source when the import fails and finishes when it works`() =
        runTest(timeout = 30.seconds) {
            val vm = env.sourceEditorViewModel()
            vm.start(null, SourceType.M3U_URL)

            vm.save()
            assertEquals(
                setOf(SourceValidation.Field.NAME, SourceValidation.Field.LOCATION),
                vm.state.value.errors.keys,
            )

            vm.onName("Mi lista")
            vm.onLocation("https://example.com/list.m3u")
            assertTrue(
                vm.state.value.errors
                    .isEmpty(),
            )

            env.opener.error = ImportError.Http(404)
            vm.save()
            val failed = run { vm.state.first { !it.saving && it.importError != null } }
            assertEquals(ImportError.Http(404), failed.importError)
            assertFalse(failed.done)
            val savedId = assertNotNull(failed.sourceId)
            assertEquals("Mi lista", env.sourceRepository.getSource(savedId)?.name)

            env.opener.error = null
            env.opener.content = "#EXTM3U\n#EXTINF:-1 group-title=\"G\",Canal\nhttp://h/1\n"
            vm.onName("Mi lista 2")
            vm.save()
            val done = run { vm.state.first { it.done } }
            assertEquals(savedId, done.sourceId, "saving again edits the same source")
            assertEquals("Mi lista 2", env.sourceRepository.getSource(savedId)?.name)
            assertEquals(
                1,
                env.channelRepository
                    .observeAllChannels(savedId)
                    .first()
                    .size,
            )
            assertEquals(
                1,
                env.sourceRepository
                    .observeSources()
                    .first()
                    .size,
            )
        }

    @Test
    fun `source editor preloads an existing source and a chosen file names the source`() =
        runTest(timeout = 30.seconds) {
            val id = env.seed("Vieja")
            val vm = env.sourceEditorViewModel()
            vm.start(id, SourceType.M3U_URL)
            val loaded = run { vm.state.first { it.name.isNotEmpty() } }
            assertEquals("Vieja", loaded.name)
            assertEquals("https://example.com/Vieja.m3u", loaded.location)

            val file = env.sourceEditorViewModel()
            file.start(null, SourceType.M3U_FILE)
            file.onFileChosen("content://docs/1", "canales.m3u")
            assertEquals("canales", file.state.value.name)
            assertEquals("content://docs/1", file.state.value.location)
        }

    @Test
    fun `source editor creates an Xtream account, keeps its password out of the state after loading and edits it`() =
        runTest(timeout = 30.seconds) {
            env.xtreamOpener.api[null] =
                """{"user_info":{"auth":1,"status":"Active","allowed_output_formats":["m3u8"]}}"""
            env.xtreamOpener.api["get_live_categories"] = """[{"category_id":"1","category_name":"Cine"}]"""
            env.xtreamOpener.api["get_live_streams"] =
                """[{"name":"Canal","stream_id":5,"category_id":"1"}]"""
            val vm = env.sourceEditorViewModel()
            vm.start(null, SourceType.XTREAM)

            vm.save()
            assertEquals(
                setOf(
                    SourceValidation.Field.NAME,
                    SourceValidation.Field.LOCATION,
                    SourceValidation.Field.USERNAME,
                    SourceValidation.Field.PASSWORD,
                ),
                vm.state.value.errors.keys,
            )

            vm.onName("Mi cuenta")
            vm.onLocation("http://xt.example.com:8080")
            vm.onUsername("demo")
            vm.onPassword("s3cret-pass")
            vm.save()
            val done = run { vm.state.first { it.done } }
            val id = assertNotNull(done.sourceId)
            assertEquals(
                1,
                env.channelRepository
                    .observeAllChannels(id)
                    .first()
                    .size,
            )

            // Al reabrirla para editarla no se vuelve a mostrar la contraseña y se puede dejar en blanco.
            val edit = env.sourceEditorViewModel()
            edit.start(id, SourceType.XTREAM)
            val loaded = run { edit.state.first { it.name.isNotEmpty() } }
            assertEquals("demo", loaded.username)
            assertEquals("", loaded.password)
            assertTrue(loaded.passwordSaved)
            edit.onName("Renombrada")
            edit.save()
            run { edit.state.first { it.done } }
            assertEquals("Renombrada", env.sourceRepository.getSource(id)?.name)
        }
}
