package io.github.hanryu27.openiptv.core.parser.xmltv

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XmlTvParserTest {
    private fun resource(name: String): InputStream =
        checkNotNull(javaClass.getResourceAsStream("/xmltv/$name")) { "falta $name" }

    private fun parse(
        input: InputStream,
        window: TimeWindow? = null,
    ): List<XmlTvItem> = XmlTvParser.parse(StaxXmlReader(XmlTvParser.openMaybeGzip(input)), window).toList()

    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `reads channels and programmes`() {
        val items = parse(resource("basic.xml"))
        val channels = items.filterIsInstance<XmlTvChannel>()
        val programmes = items.filterIsInstance<XmlTvProgramme>()

        assertEquals(listOf("la1.es", "canal2.es"), channels.map { it.id })
        assertEquals(listOf("La 1", "La 1 HD"), channels[0].displayNames)
        assertEquals("https://example.com/la1.png", channels[0].iconUrl)
        assertNull(channels[1].iconUrl)

        assertEquals(3, programmes.size)
        val news = programmes[0]
        assertEquals("la1.es", news.channelId)
        assertEquals(millis("2026-10-22T13:00:00Z"), news.startMillis)
        assertEquals(millis("2026-10-22T14:00:00Z"), news.stopMillis)
        assertEquals("Telediario", news.title)
        assertEquals("Informativo & actualidad.", news.description)
        assertEquals("Noticias", news.category)
    }

    @Test
    fun `keeps CDATA text and ignores empty descriptions`() {
        val programmes = parse(resource("basic.xml")).filterIsInstance<XmlTvProgramme>()
        assertEquals("Cine <b>de</b> tarde", programmes[1].title)
        assertNull(programmes[2].description)
        assertNull(programmes[2].category)
    }

    @Test
    fun `skips broken programmes without aborting`() {
        val programmes = parse(resource("broken.xml")).filterIsInstance<XmlTvProgramme>()
        assertEquals(listOf("Válido"), programmes.map { it.title })
    }

    @Test
    fun `drops programmes outside the window`() {
        val window = TimeWindow(millis("2026-10-22T13:30:00Z"), millis("2026-10-22T14:30:00Z"))
        val titles = parse(resource("basic.xml"), window).filterIsInstance<XmlTvProgramme>().map { it.title }
        // El Telediario (13:00-14:00 UTC) y Cine (14:00-15:00 UTC) tocan la ventana; Magacín (13:00-14:00) también.
        assertEquals(listOf("Telediario", "Cine <b>de</b> tarde", "Magacín"), titles)

        val later = TimeWindow(millis("2026-10-22T14:00:00Z"), millis("2026-10-22T15:00:00Z"))
        val remaining = parse(resource("basic.xml"), later).filterIsInstance<XmlTvProgramme>().map { it.title }
        assertEquals(listOf("Cine <b>de</b> tarde"), remaining)
    }

    @Test
    fun `reads gzip by magic bytes whatever the name`() {
        val bytes = resource("basic.xml").readBytes()
        val gzipped =
            ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()
        val items = parse(ByteArrayInputStream(gzipped))
        assertEquals(parse(ByteArrayInputStream(bytes)), items)
        assertEquals(5, items.size)
    }

    @Test
    fun `dates in every shape`() {
        val expected = millis("2026-10-22T13:00:00Z")
        assertEquals(expected, XmlTvDates.parse("20261022150000 +0200"))
        assertEquals(expected, XmlTvDates.parse("20261022150000+0200"))
        assertEquals(expected, XmlTvDates.parse("20261022150000 +02:00"))
        assertEquals(expected, XmlTvDates.parse("20261022130000"))
        assertEquals(expected, XmlTvDates.parse("20261022130000 UTC"))
        assertEquals(expected, XmlTvDates.parse("20261022130000 Z"))
        assertEquals(expected, XmlTvDates.parse("202610221300 +0000"))
        assertEquals(expected, XmlTvDates.parse("2026102213 +0000"))
        assertEquals(millis("2026-10-22T00:00:00Z"), XmlTvDates.parse("20261022"))
        assertEquals(millis("2026-10-22T18:30:00Z"), XmlTvDates.parse("20261022150000 -0330"))
    }

    @Test
    fun `invalid dates are null`() {
        assertNull(XmlTvDates.parse(null))
        assertNull(XmlTvDates.parse(""))
        assertNull(XmlTvDates.parse("nonsense"))
        assertNull(XmlTvDates.parse("2026"))
        assertNull(XmlTvDates.parse("20261322150000 +0200"))
        assertNull(XmlTvDates.parse("20261022256000 +0200"))
    }

    @Test
    fun `streams a very large file without keeping it in memory`() {
        // ~60 MB generados sobre la marcha: si el parser acumulase el documento, la prueba lo notaría en la memoria.
        val total = LARGE_COUNT
        val generated = GeneratedXmlTv(total)
        val started = System.nanoTime()
        var programmes = 0
        XmlTvParser.parse(StaxXmlReader(generated)).forEach { if (it is XmlTvProgramme) programmes++ }
        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        assertEquals(total, programmes)
        assertTrue(generated.bytesRead > LARGE_MIN_BYTES, "solo ${generated.bytesRead} bytes")
        assertTrue(elapsedMs < MAX_MS, "tardó $elapsedMs ms")
    }

    /** XMLTV sintético de [count] programas, generado por trozos bajo demanda. */
    private class GeneratedXmlTv(
        private val count: Int,
    ) : InputStream() {
        private var next = -1
        private var buffer = ByteArray(0)
        private var position = 0
        var bytesRead = 0L
            private set

        override fun read(): Int {
            while (position >= buffer.size) {
                if (!refill()) return -1
            }
            bytesRead++
            return buffer[position++].toInt() and BYTE_MASK
        }

        private fun refill(): Boolean {
            val text =
                when {
                    next < -1 -> return false
                    next == -1 -> "<tv><channel id=\"c\"><display-name>C</display-name></channel>"
                    next >= count -> "</tv>"
                    else ->
                        "<programme start=\"20261022150000 +0200\" stop=\"20261022160000 +0200\" channel=\"c\">" +
                            "<title lang=\"es\">Programa $next</title><desc lang=\"es\">${"Descripción. ".repeat(
                                DESC_REPEAT,
                            )}" +
                            "</desc><category>Cat</category></programme>"
                }
            next = if (next >= count) Int.MIN_VALUE else next + 1
            buffer = text.toByteArray()
            position = 0
            return true
        }
    }

    private companion object {
        const val LARGE_COUNT = 150_000
        const val DESC_REPEAT = 25
        const val LARGE_MIN_BYTES = 50_000_000L
        const val MAX_MS = 60_000
        const val NANOS_PER_MILLI = 1_000_000
        const val BYTE_MASK = 0xFF
    }
}
