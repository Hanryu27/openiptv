package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.catalog.DefaultXtreamCatalogRepository
import io.github.hanryu27.openiptv.core.data.repo.StreamUrlResolver
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.VodKind
import io.github.hanryu27.openiptv.core.model.VodRequest
import io.github.hanryu27.openiptv.core.model.XtreamUrls
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Catálogo de películas y series de Xtream, bajo demanda y con caché breve (REQ-XT-02, REQ-XT-03). */
@RunWith(RobolectricTestRunner::class)
class CatalogTest {
    private lateinit var env: TestEnv
    private lateinit var catalog: DefaultXtreamCatalogRepository

    @Before
    fun setUp() {
        env = TestEnv()
        catalog = DefaultXtreamCatalogRepository(env.sources, env.xtreamOpener, env.secrets, env.clock)
    }

    @After
    fun tearDown() = env.close()

    private fun resource(name: String) =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }.bufferedReader().readText()

    private suspend fun account(): Long =
        env.sources.add(
            SourceDraft(SourceType.XTREAM, "Cuenta", "http://xt.example.com", username = "demo", password = "pw"),
        )

    private fun serve() {
        env.xtreamOpener.api["get_vod_categories"] = resource("categories.json")
        env.xtreamOpener.api["get_series_categories"] = resource("categories.json")
        env.xtreamOpener.api["get_vod_streams"] = resource("vod-streams.json")
        env.xtreamOpener.api["get_vod_info"] = resource("vod-info.json")
        env.xtreamOpener.api["get_series"] = resource("series.json")
        env.xtreamOpener.api["get_series_info"] = resource("series-info.json")
    }

    @Test
    fun `categories and movies are read, filtering by category when asked`() =
        runTest {
            serve()
            val id = account()

            val categories = catalog.categories(id, CatalogKind.MOVIES)
            val movies = catalog.movies(id, "10")

            assertEquals(listOf("Nacionales", "Deportes", ""), categories.map { it.name })
            assertEquals(listOf("Película Uno (2019)", "Película Dos"), movies.map { it.title })
            assertEquals(mapOf("category_id" to "10"), env.xtreamOpener.params.last())
            catalog.movies(id, null)
            assertEquals(emptyMap(), env.xtreamOpener.params.last())
        }

    @Test
    fun `results are remembered for a few minutes`() =
        runTest {
            serve()
            val id = account()
            catalog.movies(id, "10")
            catalog.movies(id, "10")
            assertEquals(1, env.xtreamOpener.requests.count { it == "get_vod_streams" })

            env.clock.millis += TimeUnit.MINUTES.toMillis(11)
            catalog.movies(id, "10")
            assertEquals(2, env.xtreamOpener.requests.count { it == "get_vod_streams" })

            catalog.clearCache()
            catalog.movies(id, "10")
            assertEquals(3, env.xtreamOpener.requests.count { it == "get_vod_streams" })
        }

    @Test
    fun `a movie card adds plot and cast to what the list knew`() =
        runTest {
            serve()
            val id = account()
            val movie = catalog.movies(id, null).last()

            val detail = catalog.movieDetail(id, movie)

            assertEquals(movie.id, detail.movie.id)
            assertEquals("Una película de prueba.", detail.plot)
            assertEquals("Actor Uno, Actriz Dos", detail.cast)
            assertEquals("01:45:00", detail.duration)
            assertEquals(mapOf("vod_id" to movie.id.toString()), env.xtreamOpener.params.last())
        }

    @Test
    fun `a movie card still works if the server has no info`() =
        runTest {
            serve()
            env.xtreamOpener.api["get_vod_info"] = "{}"
            val id = account()
            val movie = catalog.movies(id, null).first()

            val detail = catalog.movieDetail(id, movie)

            assertEquals(movie.title, detail.movie.title)
            assertNull(detail.plot)
        }

    @Test
    fun `a series card gives its seasons and episodes in order`() =
        runTest {
            serve()
            val id = account()
            val summary = catalog.series(id, null).first()

            val detail = catalog.seriesDetail(id, summary)

            assertEquals(listOf(1, 2), detail.seasons)
            assertEquals(listOf("Primero", "Segundo"), detail.episodesOf(1).map { it.title })
            assertEquals("A, B", detail.cast)
            assertEquals(mapOf("series_id" to "9001"), env.xtreamOpener.params.last())
        }

    @Test
    fun `a series without episodes data is reported as empty`() =
        runTest {
            serve()
            env.xtreamOpener.api["get_series_info"] = "[]"
            val id = account()
            val summary = catalog.series(id, null).first()

            val e = assertFailsWith<ImportException> { catalog.seriesDetail(id, summary) }
            assertEquals(ImportError.Empty, e.error)
        }

    @Test
    fun `problems are reported with a reason`() =
        runTest {
            serve()
            val id = account()
            env.secrets.remove(assertNotNull(env.sources.getSource(id)?.credentialRef))
            assertEquals(
                ImportError.PasswordMissing,
                assertFailsWith<ImportException> { catalog.movies(id, null) }.error,
            )

            val m3u = env.addUrlSource()
            assertEquals(ImportError.Unknown, assertFailsWith<ImportException> { catalog.movies(m3u, null) }.error)

            val other = account()
            env.xtreamOpener.failure = ImportError.Http(403)
            assertEquals(ImportError.Http(403), assertFailsWith<ImportException> { catalog.series(other, null) }.error)
        }

    @Test
    fun `requests travel as ids and are rebuilt, and the service resolves them with the password`() =
        runTest {
            val id = account()
            val request = VodRequest(id, VodKind.EPISODE, 7001, "mkv", "Primero")

            assertEquals("vod:EPISODE:$id:7001:mkv", request.mediaId)
            assertEquals(request.copy(title = "", artworkUrl = null), VodRequest.parse(request.mediaId))
            assertNull(VodRequest.parse("123"))
            assertNull(VodRequest.parse("vod:ALGO:1:2:mp4"))
            assertNull(VodRequest.parse("vod:MOVIE:x:2:mp4"))

            val resolver = StreamUrlResolver(env.secrets)
            val source = assertNotNull(env.sources.getSource(id))
            assertEquals("http://xt.example.com/series/demo/pw/7001.mkv", resolver.resolveVod(request, source))
            val movie = request.copy(kind = VodKind.MOVIE, id = 501, extension = null)
            assertEquals("http://xt.example.com/movie/demo/pw/501.mp4", resolver.resolveVod(movie, source))
            val m3u = assertNotNull(env.sources.getSource(env.addUrlSource()))
            assertNull(resolver.resolveVod(request, m3u))
            env.secrets.remove(assertNotNull(source.credentialRef))
            assertNull(resolver.resolveVod(request, source))
        }

    @Test
    fun `the extension is checked before it goes into a URL`() {
        assertEquals(
            "http://h/movie/u/p/1.mp4",
            XtreamUrls.vod("http://h", "u", "p", VodRequest(0, VodKind.MOVIE, 1, "../../etc", "")),
        )
        assertEquals(
            "http://h/movie/u/p/1.avi",
            XtreamUrls.vod("http://h/", "u", "p", VodRequest(0, VodKind.MOVIE, 1, "avi", "")),
        )
    }
}
