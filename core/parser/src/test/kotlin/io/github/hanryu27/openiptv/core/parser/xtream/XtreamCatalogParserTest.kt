package io.github.hanryu27.openiptv.core.parser.xtream

import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XtreamCatalogParserTest {
    private fun resource(name: String): InputStream =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }

    @Test
    fun `movies skip entries without id or name and tolerate types`() {
        val movies = XtreamCatalogParser.parseVodStreams(resource("vod-streams.json")).toList()

        assertEquals(listOf("Película Uno (2019)", "Película Dos"), movies.map { it.name })
        assertEquals(501L, movies[0].streamId)
        assertEquals("https://example.com/p1.jpg", movies[0].posterUrl)
        assertEquals("10", movies[0].categoryId)
        assertEquals("7.5", movies[0].rating)
        assertEquals("mkv", movies[0].extension)
        assertEquals(502L, movies[1].streamId)
        assertNull(movies[1].posterUrl)
        assertNull(movies[1].rating)
        assertEquals("11", movies[1].categoryId)
    }

    @Test
    fun `movie info gives the card`() {
        val info = assertNotNull(XtreamCatalogParser.parseVodInfo(resource("vod-info.json")))

        assertEquals(501L, info.streamId)
        assertEquals("Película Uno (2019)", info.name)
        assertEquals("https://example.com/p1.jpg", info.posterUrl)
        assertEquals("https://example.com/b1.jpg", info.backdropUrl)
        assertEquals("Una película de prueba.", info.plot)
        assertEquals("Actor Uno, Actriz Dos", info.cast)
        assertEquals("Directora", info.director)
        assertEquals("Drama", info.genre)
        assertEquals("2019-05-01", info.releaseDate)
        assertEquals("01:45:00", info.duration)
        assertEquals("mkv", info.extension)
    }

    @Test
    fun `series list reads both release date spellings`() {
        val series = XtreamCatalogParser.parseSeries(resource("series.json")).toList()

        assertEquals(listOf("Serie Uno", "Serie Dos"), series.map { it.name })
        assertEquals(9001L, series[0].seriesId)
        assertEquals("https://example.com/s1.jpg", series[0].coverUrl)
        assertEquals("Comedia", series[0].genre)
        assertEquals("2020-01-01", series[0].releaseDate)
        assertEquals("2018-03-03", series[1].releaseDate)
        assertNull(series[1].coverUrl)
        assertEquals("21", series[1].categoryId)
    }

    @Test
    fun `series info orders episodes by season and number and skips broken ones`() {
        val info = assertNotNull(XtreamCatalogParser.parseSeriesInfo(resource("series-info.json")))

        assertEquals("Serie Uno", info.name)
        assertEquals(listOf("Primero", "Segundo", "S2E1"), info.episodes.map { it.title })
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), info.episodes.map { it.season to it.number })
        val first = info.episodes.first()
        assertEquals(7001L, first.id)
        assertEquals("mkv", first.extension)
        assertEquals("00:42:00", first.duration)
        assertEquals("Empieza.", first.plot)
        assertEquals("https://example.com/e2.jpg", info.episodes[1].imageUrl)
    }

    @Test
    fun `series info accepts episodes as a list of seasons`() {
        val info = assertNotNull(XtreamCatalogParser.parseSeriesInfo(resource("series-info-array.json")))

        assertEquals(listOf(1 to 1, 2 to 1), info.episodes.map { it.season to it.number })
    }

    @Test
    fun `empty or foreign responses are null or empty`() {
        assertNull(XtreamCatalogParser.parseSeriesInfo(resource("series-info-empty.json")))
        assertNull(XtreamCatalogParser.parseVodInfo(resource("series-info-empty.json")))
        assertTrue(XtreamCatalogParser.parseVodStreams(resource("live-streams-error.json")).toList().isEmpty())
        assertTrue(XtreamCatalogParser.parseSeries(resource("live-streams-empty.json")).toList().isEmpty())
    }
}
