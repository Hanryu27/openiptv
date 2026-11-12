package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.catalog.DefaultListVideosRepository
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.catalogKindOfUrl
import io.github.hanryu27.openiptv.core.model.parseEpisodeName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Películas y series que vienen dentro de una lista M3U (D40). */
@RunWith(RobolectricTestRunner::class)
class ListVideosTest {
    private lateinit var env: TestEnv
    private lateinit var videos: DefaultListVideosRepository

    @Before
    fun setUp() {
        env = TestEnv()
        videos = DefaultListVideosRepository(env.database, env.settings)
    }

    @After
    fun tearDown() = env.close()

    private suspend fun importList(): Long {
        env.opener.reply =
            Reply.Content(
                playlist(
                    Triple("La 1", "http://h/live/u/p/1.ts", "Nacionales"),
                    Triple("Partido 1", "http://h/movie/u/p/10.mkv", "Replays"),
                    Triple("Partido 2", "http://h/movie/u/p/11.mkv", "Replays"),
                    Triple("Serie S01E01", "http://h/series/u/p/20.mp4", "Series ES"),
                    Triple("Peli rara", "http://h/other/30.mp4", "Cine suelto"),
                ),
            )
        return env.addUrlSource().also { env.sources.refresh(it).getOrThrow() }
    }

    @Test
    fun `the kind of a url comes from its xtream path`() {
        assertEquals(CatalogKind.MOVIES, catalogKindOfUrl("http://h/movie/u/p/1.mkv"))
        assertEquals(CatalogKind.SERIES, catalogKindOfUrl("http://h/series/u/p/1.mp4"))
        assertNull(catalogKindOfUrl("http://h/live/u/p/1.ts"))
    }

    @Test
    fun `groups of movie and series urls are found and live groups are not`() =
        runTest {
            val id = importList()

            assertEquals(setOf(id), videos.sourcesWithVideos())
            assertEquals(listOf("Replays"), videos.categories(id, CatalogKind.MOVIES).map { it.id })
            assertEquals(listOf("Series ES"), videos.categories(id, CatalogKind.SERIES).map { it.id })
            assertEquals(
                listOf("Partido 1", "Partido 2"),
                videos.channels(id, CatalogKind.MOVIES, "Replays").map { it.name },
            )
            assertEquals(2, videos.channels(id, CatalogKind.MOVIES, null).size)
        }

    @Test
    fun `groups report how many of their channels are movies or series and tell vod from live`() =
        runTest {
            val id = importList()

            val groups =
                env.channels
                    .observeGroups(id)
                    .first()
                    .associateBy { it.title }
            assertEquals(0, groups.getValue("Nacionales").videoCount)
            assertEquals(2, groups.getValue("Replays").videoCount)
            assertEquals(1, groups.getValue("Series ES").videoCount)
            assertTrue(groups.getValue("Replays").isVod(emptySet()))
            assertTrue(!groups.getValue("Nacionales").isVod(emptySet()))
            assertTrue(groups.getValue("Cine suelto").isVod(setOf("Cine suelto")))
        }

    @Test
    fun `a list without video urls has no cinema until a group is marked`() =
        runTest {
            env.opener.reply = Reply.Content(playlist(Triple("Peli rara", "http://h/other/30.mp4", "Cine suelto")))
            val id = env.addUrlSource().also { env.sources.refresh(it).getOrThrow() }
            assertTrue(videos.sourcesWithVideos().isEmpty())

            videos.setShownInCinema(id, "Cine suelto", true)
            assertEquals(setOf(id), videos.sourcesWithVideos())
            assertEquals(listOf("Peli rara"), videos.channels(id, CatalogKind.MOVIES, null).map { it.name })

            videos.setShownInCinema(id, "Cine suelto", false)
            assertTrue(videos.sourcesWithVideos().isEmpty())
        }

    @Test
    fun `a hidden group does not show in cinema`() =
        runTest {
            val id = importList()
            env.channels.setGroupHidden(id, "Replays", true)

            assertTrue(videos.categories(id, CatalogKind.MOVIES).isEmpty())
        }

    @Test
    fun `marking a group without a source marks it in every source that has it`() =
        runTest {
            val first = importList()
            val second = env.addUrlSource("Second").also { env.sources.refresh(it).getOrThrow() }

            videos.setShownInCinema(null, "Nacionales", true)

            assertEquals(
                setOf(first, second),
                videos
                    .markedGroups()
                    .first()
                    .map { it.sourceId }
                    .toSet(),
            )
        }

    @Test
    fun `episode names are split into series, season, number and title`() {
        val plain = parseEpisodeName("Mujer S01 E01")
        assertEquals(Triple("Mujer", 1, 1), plain?.let { Triple(it.series, it.season, it.number) })
        assertEquals(
            Triple("Utopia (2020)", 3, 12),
            parseEpisodeName("Utopia (2020) S03E12")?.let {
                Triple(it.series, it.season, it.number)
            },
        )
        assertEquals("El piloto", parseEpisodeName("Dark - S02.E05 - El piloto")?.title)
        assertNull(parseEpisodeName("Partido 1"))
        assertNull(parseEpisodeName("S01 E01"))
    }

    @Test
    fun `episodes of the same series are grouped and ordered`() =
        runTest {
            env.opener.reply =
                Reply.Content(
                    playlist(
                        Triple("Mujer S01 E02", "http://h/series/u/p/2.mp4", "SER"),
                        Triple("Otra S01 E01", "http://h/series/u/p/3.mp4", "SER"),
                        Triple("MUJER S01 E01", "http://h/series/u/p/1.mp4", "SER"),
                        Triple("Mujer S02 E01", "http://h/series/u/p/4.mp4", "SER"),
                        Triple("Sin formato", "http://h/series/u/p/5.mp4", "SER"),
                    ),
                )
            val id = env.addUrlSource().also { env.sources.refresh(it).getOrThrow() }

            val series = videos.series(id, null)
            assertEquals(listOf("Mujer", "Otra", "Sin formato"), series.map { it.title })
            assertEquals(listOf(3, 1, 1), series.map { it.episodeCount })

            val episodes = videos.episodes(id, series.first().firstChannelId)
            assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), episodes.map { it.season to it.number })
            assertTrue(videos.isList(id))
        }
}
