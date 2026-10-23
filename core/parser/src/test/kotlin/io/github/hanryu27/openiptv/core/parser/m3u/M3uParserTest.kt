package io.github.hanryu27.openiptv.core.parser.m3u

import java.io.StringReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class M3uParserTest {
    private val parser = M3uParser()

    private fun parseResource(
        name: String,
        streamUrl: String? = null,
    ): M3uPlaylist {
        val stream = checkNotNull(javaClass.getResourceAsStream("/m3u/$name")) { "Missing fixture $name" }
        return parser.parse(stream, streamUrl)
    }

    @Test
    fun `parses a basic list with three channels and groups`() {
        val playlist = parseResource("basic.m3u")
        val entries = playlist.entries.toList()

        assertFalse(playlist.isHlsStream)
        assertTrue(playlist.hasHeader)
        assertEquals(listOf("https://example.com/epg.xml.gz", "https://example.com/epg2.xml"), playlist.header.epgUrls)
        assertEquals(1.0, playlist.header.tvgShift)
        assertEquals(3, entries.size)

        val first = entries[0]
        assertEquals("Canal Uno HD", first.name)
        assertEquals("https://example.com/live/uno/index.m3u8", first.url)
        assertEquals("canal1.example", first.tvgId)
        assertEquals("Canal Uno", first.tvgName)
        assertEquals("https://example.com/logos/uno.png", first.logoUrl)
        assertEquals(1, first.channelNumber)
        assertEquals("Nacionales", first.groupTitle)

        val second = entries[1]
        assertEquals("http://example.com:8000/live/dos.ts", second.url)
        assertEquals("default", second.catchup)
        assertEquals(3, second.catchupDays)
        assertEquals("https://example.com/catchup/{utc}", second.catchupSource)

        val third = entries[2]
        assertNull(third.tvgId, "an empty tvg-id must be reported as absent")
        assertEquals("Deportes", third.groupTitle)
        assertEquals("Deportes Uno", third.name)
    }

    @Test
    fun `handles commas and quotes inside attributes and names`() {
        val entries = parseResource("commas-quotes.m3u").entries.toList()

        assertEquals(3, entries.size)
        assertEquals("Noticias, 24 horas", entries[0].tvgName)
        assertEquals("Info, Actualidad", entries[0].groupTitle)
        // The display name is whatever follows the last comma outside quotes.
        assertEquals("24 horas", entries[0].name)
        assertEquals("b.example", entries[1].tvgId)
        assertEquals("Radio \"Sur\"", entries[1].tvgName)
        assertEquals("Musica", entries[1].groupTitle)
        assertEquals("Radio \"Sur\"", entries[1].name)
        assertEquals("c.example", entries[2].tvgId)
        assertEquals("L'Equipe TV", entries[2].name)
    }

    @Test
    fun `accepts CRLF line endings and a BOM`() {
        val playlist = parseResource("crlf-bom.m3u")
        val entries = playlist.entries.toList()

        assertEquals(listOf("Canal X", "Canal Y"), entries.map { it.name })
        assertEquals(listOf("https://example.com/x.m3u8", "https://example.com/y.m3u8"), entries.map { it.url })
        assertEquals("x.example", entries[0].tvgId)
    }

    @Test
    fun `applies EXTGRP and EXTVLCOPT to the next stream only`() {
        val entries = parseResource("extgrp-vlcopt.m3u").entries.toList()

        assertEquals(4, entries.size)
        assertEquals("Radio", entries[0].groupTitle)
        assertNull(entries[0].userAgent)

        assertEquals("Tele", entries[1].groupTitle)
        assertEquals("Mozilla/5.0 (Test)", entries[1].userAgent)
        assertEquals("https://example.com/", entries[1].referrer)
        assertEquals("https://example.com/opts/index.m3u8", entries[1].url)

        assertNull(entries[2].groupTitle, "EXTGRP must not leak into later channels")
        assertNull(entries[2].userAgent)
        assertNull(entries[2].referrer)

        assertEquals("AttrAgent/1.0", entries[3].userAgent)
    }

    @Test
    fun `skips broken entries and keeps the valid ones`() {
        val entries = parseResource("broken-mixed.m3u").entries.toList()

        // Entries without a usable name fall back to their URL.
        assertEquals(
            listOf(
                "Valido 1",
                "Valido 2",
                "https://example.com/sin-extinf.m3u8",
                "Valido 3",
                "https://example.com/sin-nombre.m3u8",
            ),
            entries.map { it.name },
        )
        assertEquals(
            listOf(
                "https://example.com/ok1.m3u8",
                "https://example.com/ok2.m3u8",
                "https://example.com/sin-extinf.m3u8",
                "https://example.com/ok3.m3u8",
                "https://example.com/sin-nombre.m3u8",
            ),
            entries.map { it.url },
        )
        assertEquals("sin-nombre.example", entries.last().tvgId)
        assertTrue(entries.none { it.url.contains("invalida") })
    }

    @Test
    fun `parses a list without the EXTM3U header`() {
        val playlist = parseResource("no-header.m3u")
        val entries = playlist.entries.toList()

        assertEquals(M3uHeader(), playlist.header)
        assertFalse(playlist.hasHeader)
        assertEquals(2, entries.size)
        assertEquals("Canal A", entries[0].name)
        assertEquals("Sin cabecera", entries[0].groupTitle)
        // A URL without EXTINF becomes a channel named after its URL.
        assertEquals("https://example.com/b.ts", entries[1].name)
        assertEquals("https://example.com/b.ts", entries[1].url)
    }

    @Test
    fun `detects a master HLS playlist as a single stream`() {
        val sourceUrl = "https://example.com/hls/master.m3u8"
        val playlist = parseResource("hls-master.m3u8", sourceUrl)
        val entries = playlist.entries.toList()

        assertTrue(playlist.isHlsStream)
        assertEquals(1, entries.size)
        assertEquals(sourceUrl, entries[0].url)
        assertEquals("master.m3u8", entries[0].name)
    }

    @Test
    fun `detects a media HLS playlist even though it contains EXTINF lines`() {
        val playlist = parseResource("hls-media.m3u8")

        assertTrue(playlist.isHlsStream)
        assertTrue(playlist.entries.toList().isEmpty(), "without a source URL no channel can be produced")
    }

    @Test
    fun `parses 50000 entries quickly`() {
        val count = 50_000
        val content =
            buildString {
                append("#EXTM3U\n")
                repeat(count) { i ->
                    append("#EXTINF:-1 tvg-id=\"ch$i.example\" tvg-name=\"Channel $i\" ")
                    append("tvg-logo=\"https://example.com/logos/$i.png\" group-title=\"Group ${i % 50}\",Channel $i\n")
                    append("http://example.com:8000/live/$i.ts\n")
                }
            }

        var parsed = 0
        val elapsed =
            measureTime {
                parsed = parser.parse(StringReader(content)).entries.count()
            }

        assertEquals(count, parsed)
        assertTrue(elapsed < 5.seconds, "parsing took $elapsed")
    }

    @Test
    fun `reads the catch-up defaults of the header and the one of each channel`() {
        val text =
            "#EXTM3U catchup=\"append\" catchup-days=\"3\" catchup-source=\"?utc={utc}&lutc={lutc}\"\n" +
                "#EXTINF:-1 catchup=\"shift\" catchup-days=\"7\",Uno\nhttp://h/1\n" +
                "#EXTINF:-1,Dos\nhttp://h/2\n"

        val playlist = parser.parse(StringReader(text))
        val entries = playlist.entries.toList()

        assertEquals("append", playlist.header.catchup)
        assertEquals(3, playlist.header.catchupDays)
        assertEquals("?utc={utc}&lutc={lutc}", playlist.header.catchupSource)
        assertEquals("shift", entries[0].catchup)
        assertEquals(7, entries[0].catchupDays)
        assertNull(entries[1].catchup)
    }
}
