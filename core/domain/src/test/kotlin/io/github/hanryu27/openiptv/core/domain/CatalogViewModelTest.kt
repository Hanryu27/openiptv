package io.github.hanryu27.openiptv.core.domain

import io.github.hanryu27.openiptv.core.domain.viewmodel.episodeTitle
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Episode
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CatalogViewModelTest {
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

    private fun resource(name: String) =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }.bufferedReader().readText()

    private fun serve() {
        with(env.xtreamOpener.api) {
            put("get_vod_categories", resource("categories.json"))
            put("get_series_categories", resource("categories.json"))
            put("get_vod_streams", resource("vod-streams.json"))
            put(
                "get_vod_streams?category_id=2",
                """[{"stream_id":900,"name":"De deportes","container_extension":"mp4"}]""",
            )
            put("get_vod_info", resource("vod-info.json"))
            put("get_series", resource("series.json"))
            put("get_series_info", resource("series-info.json"))
        }
    }

    private suspend fun account(name: String = "Cuenta") =
        env.sourceRepository.add(
            SourceDraft(SourceType.XTREAM, name, "http://xt.example.com", username = "demo", password = "pw"),
        )

    @Test
    fun `without an Xtream account the catalog is empty and says so`() =
        runTest(timeout = 30.seconds) {
            env.seed("Solo M3U", "Canal" to "G")
            val vm = env.catalogViewModel()

            val state = vm.state.first { !it.loading }

            assertTrue(state.accounts.isEmpty())
            assertNull(state.accountId)
            assertEquals(emptyList(), state.items)
        }

    @Test
    fun `it opens the first category of the first account and loads its movies`() =
        runTest(timeout = 30.seconds) {
            serve()
            val id = account()
            val vm = env.catalogViewModel()

            val state = vm.state.first { it.items?.isNotEmpty() == true }

            assertEquals(id, state.accountId)
            assertEquals("1", state.categoryId)
            assertEquals(listOf("Película Uno (2019)", "Película Dos"), state.items?.map { it.title })
            assertEquals("★ 7.5", state.items?.first()?.subtitle)
            assertEquals(3, state.categories?.size)
        }

    @Test
    fun `changing category, kind and searching work on what was loaded`() =
        runTest(timeout = 30.seconds) {
            serve()
            account()
            val vm = env.catalogViewModel()
            vm.state.first { it.items?.isNotEmpty() == true }

            vm.selectCategory("2")
            assertEquals(
                listOf("De deportes"),
                vm.state
                    .first { it.categoryId == "2" && !it.loading }
                    .items
                    ?.map { it.title },
            )

            vm.selectCategory(null)
            val all = vm.state.first { it.categoryId == null && it.items?.size == 2 }
            assertEquals(2, all.items?.size)

            vm.onQuery("dos")
            assertEquals(
                listOf("Película Dos"),
                vm.state
                    .first { it.query == "dos" }
                    .items
                    ?.map { it.title },
            )
            vm.onQuery("")

            vm.setKind(CatalogKind.SERIES)
            val series = vm.state.first { it.kind == CatalogKind.SERIES && it.items?.isNotEmpty() == true }
            assertEquals(listOf("Serie Uno", "Serie Dos"), series.items?.map { it.title })
            assertEquals("Comedia", series.items?.first()?.subtitle)
        }

    @Test
    fun `a failing server shows the reason and reload tries again`() =
        runTest(timeout = 30.seconds) {
            account()
            val vm = env.catalogViewModel()

            val failed = vm.state.first { !it.loading && it.error != null }
            assertEquals(ImportError.Unreachable, failed.error)

            serve()
            vm.reload()
            assertNull(vm.state.first { it.items?.isNotEmpty() == true }.error)
        }

    @Test
    fun `several accounts can be chosen`() =
        runTest(timeout = 30.seconds) {
            serve()
            account("Primera")
            val second = account("Segunda")
            val vm = env.catalogViewModel()
            vm.state.first { it.items?.isNotEmpty() == true }

            vm.selectAccount(second)

            assertEquals(second, vm.state.first { it.accountId == second && it.items?.isNotEmpty() == true }.accountId)
            assertEquals(2, vm.state.value.accounts.size)
        }

    @Test
    fun `a movie card loads its details and plays through the service`() =
        runTest(timeout = 30.seconds) {
            serve()
            val id = account()
            val vm = env.movieDetailViewModel()

            vm.start(id, Movie(501, "Película Uno (2019)", null, "10", null, null))
            val ready = vm.state.first { !it.loading }

            assertEquals("Una película de prueba.", ready.detail?.plot)
            vm.play()
            assertEquals(listOf("vod:[Película Uno (2019)]:0"), env.playback.calls.filter { it.startsWith("vod") })
        }

    @Test
    fun `a movie without a card can still be played`() =
        runTest(timeout = 30.seconds) {
            val id = account()
            val vm = env.movieDetailViewModel()

            vm.start(id, Movie(1, "Sin ficha", null, null, null, "mkv"))
            val state = vm.state.first { !it.loading }

            assertNotNull(state.error)
            assertEquals("Sin ficha", state.detail?.movie?.title)
            vm.play()
            assertEquals(1, env.playback.calls.count { it.startsWith("vod") })
        }

    @Test
    fun `a series card lists seasons and playing an episode queues all of them in order`() =
        runTest(timeout = 30.seconds) {
            serve()
            val id = account()
            val vm = env.seriesDetailViewModel()

            vm.start(id, SeriesSummary(9001, "Serie Uno", null, "20", null, null, null, null))
            val ready = vm.state.first { !it.loading }

            assertEquals(1, ready.season)
            assertEquals(listOf(1, 2), ready.detail?.seasons)
            vm.selectSeason(2)
            assertEquals(2, vm.state.value.season)

            val second = ready.detail!!.episodesOf(1)[1]
            vm.play(second)
            val call = env.playback.calls.last { it.startsWith("vod") }
            assertEquals(
                "vod:[Serie Uno · S01E01 · Primero, Serie Uno · S01E02 · Segundo, Serie Uno · S02E01 · S2E1]:1",
                call,
            )
        }

    @Test
    fun `a list with movie urls shows in cinema and plays its titles as channels`() =
        runTest(timeout = 30.seconds) {
            env.opener.content =
                "#EXTM3U\n" +
                "#EXTINF:-1 group-title=\"Replays\",Partido 1\nhttp://h/movie/u/p/10.mkv\n" +
                "#EXTINF:-1 group-title=\"Replays\",Partido 2\nhttp://h/movie/u/p/11.mkv\n" +
                "#EXTINF:-1 group-title=\"Directo\",La 1\nhttp://h/live/u/p/1.ts\n"
            val id = env.sourceRepository.add(SourceDraft(SourceType.M3U_URL, "Lista", "https://example.com/l.m3u"))
            env.sourceRepository.refresh(id).getOrThrow()
            val vm = env.catalogViewModel()

            val state = vm.state.first { it.items?.isNotEmpty() == true }
            assertEquals(id, state.accountId)
            assertTrue(state.isList)
            assertEquals(listOf("Partido 1", "Partido 2"), state.items?.map { it.title })

            vm.playListed(state.items!![1])
            assertEquals("play:[Partido 1, Partido 2]:1", env.playback.calls.last { it.startsWith("play") })
        }

    @Test
    fun `series of a list are grouped, open as a card and play their episodes as channels`() =
        runTest(timeout = 30.seconds) {
            env.opener.content =
                "#EXTM3U\n" +
                "#EXTINF:-1 group-title=\"SER\",Mujer S01 E01\nhttp://h/series/u/p/1.mp4\n" +
                "#EXTINF:-1 group-title=\"SER\",Mujer S01 E02\nhttp://h/series/u/p/2.mp4\n" +
                "#EXTINF:-1 group-title=\"SER\",Mujer S02 E01\nhttp://h/series/u/p/3.mp4\n" +
                "#EXTINF:-1 group-title=\"SER\",Otra S01 E01\nhttp://h/series/u/p/4.mp4\n"
            val id = env.sourceRepository.add(SourceDraft(SourceType.M3U_URL, "Lista", "https://example.com/l.m3u"))
            env.sourceRepository.refresh(id).getOrThrow()
            val vm = env.catalogViewModel()
            vm.state.first { it.accountId == id }
            vm.setKind(CatalogKind.SERIES)

            val state = vm.state.first { it.kind == CatalogKind.SERIES && it.items?.isNotEmpty() == true }
            assertEquals(listOf("Mujer", "Otra"), state.items?.map { it.title })
            assertEquals(listOf(3, 1), state.items?.map { it.episodes })

            val detail = env.seriesDetailViewModel()
            val mujer = state.items!!.first()
            detail.start(id, SeriesSummary(mujer.id, mujer.title, null, null, null, null, null, null))
            val ready = detail.state.first { !it.loading }
            assertEquals(listOf(1, 2), ready.detail?.seasons)

            detail.play(ready.detail!!.episodesOf(1)[1])
            assertEquals(
                "play:[Mujer S01 E01, Mujer S01 E02, Mujer S02 E01]:1",
                env.playback.calls.last { it.startsWith("play") },
            )
        }

    @Test
    fun `episode titles skip empty parts`() {
        assertEquals("S · S01E02", episodeTitle("S", Episode(1, 1, 2, "", null, null, null, null)))
        assertEquals("S01E03 · Tres", episodeTitle("", Episode(1, 1, 3, "Tres", null, null, null, null)))
    }
}
