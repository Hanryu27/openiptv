package io.github.hanryu27.openiptv.core.parser.xtream

import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XtreamParserTest {
    private fun resource(name: String): InputStream =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }

    private fun text(content: String): InputStream = ByteArrayInputStream(content.toByteArray())

    @Test
    fun `account with texts as numbers`() {
        val account = assertNotNull(XtreamParser.parseAccount(resource("account-ok.json")))
        assertTrue(account.authenticated)
        assertTrue(account.isActive)
        assertEquals("Active", account.status)
        assertEquals(1_798_761_600L, account.expiresAtEpochSeconds)
        assertEquals(2, account.maxConnections)
        assertEquals(0, account.activeConnections)
        assertFalse(account.isTrial)
        assertEquals(listOf("m3u8", "ts"), account.allowedFormats)
        assertEquals("Europe/Madrid", account.timezone)
    }

    @Test
    fun `account with real numbers, null expiry and comma separated formats`() {
        val account = assertNotNull(XtreamParser.parseAccount(resource("account-numbers.json")))
        assertTrue(account.authenticated)
        assertNull(account.expiresAtEpochSeconds)
        assertEquals(1, account.maxConnections)
        assertEquals(listOf("ts", "m3u8"), account.allowedFormats)
    }

    @Test
    fun `wrong credentials are not authenticated`() {
        val account = assertNotNull(XtreamParser.parseAccount(resource("account-auth-failed.json")))
        assertFalse(account.authenticated)
        assertNull(account.status)
        assertTrue(account.allowedFormats.isEmpty())
    }

    @Test
    fun `expired account is authenticated but not active`() {
        val account = assertNotNull(XtreamParser.parseAccount(resource("account-expired.json")))
        assertTrue(account.authenticated)
        assertFalse(account.isActive)
        assertTrue(account.isTrial)
    }

    @Test
    fun `account of something that is not Xtream is null`() {
        assertNull(XtreamParser.parseAccount(text("<html>Hello</html>")))
        assertNull(XtreamParser.parseAccount(text("[]")))
        assertNull(XtreamParser.parseAccount(text("")))
        assertNull(XtreamParser.parseAccount(text("{\"foo\":1}")))
    }

    @Test
    fun `account tolerates a BOM`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bytes = bom + "{\"user_info\":{\"auth\":1,\"status\":\"Active\"}}".toByteArray()
        assertTrue(assertNotNull(XtreamParser.parseAccount(ByteArrayInputStream(bytes))).authenticated)
    }

    @Test
    fun `categories skip entries without id and accept numeric ids`() {
        val categories = XtreamParser.parseCategories(resource("categories.json"))
        assertEquals(
            listOf(XtreamCategory("1", "Nacionales"), XtreamCategory("2", "Deportes"), XtreamCategory("3", "")),
            categories,
        )
    }

    @Test
    fun `categories of an error response are empty`() {
        assertTrue(XtreamParser.parseCategories(resource("live-streams-error.json")).isEmpty())
    }

    @Test
    fun `live streams are tolerant with types and skip broken entries`() {
        val streams = XtreamParser.parseLiveStreams(resource("live-streams.json")).toList()
        assertEquals(listOf("La 1 HD", "Deportes 1", "Radio Ejemplo"), streams.map { it.name })

        val first = streams[0]
        assertEquals(101L, first.streamId)
        assertEquals(1, first.number)
        assertEquals("https://example.com/la1.png", first.iconUrl)
        assertEquals("la1.es", first.epgChannelId)
        assertEquals("1", first.categoryId)
        assertTrue(first.hasArchive)
        assertEquals(3, first.archiveDays)

        val second = streams[1]
        assertEquals(102L, second.streamId)
        assertEquals(2, second.number)
        assertNull(second.iconUrl)
        assertNull(second.epgChannelId)
        assertEquals("2", second.categoryId)
        assertFalse(second.hasArchive)
        assertNull(second.archiveDays)

        val third = streams[2]
        assertEquals(104L, third.streamId)
        assertNull(third.number)
        assertNull(third.categoryId)
    }

    @Test
    fun `live streams of an error response or an empty list are empty`() {
        assertTrue(XtreamParser.parseLiveStreams(resource("live-streams-error.json")).toList().isEmpty())
        assertTrue(XtreamParser.parseLiveStreams(resource("live-streams-empty.json")).toList().isEmpty())
        assertTrue(XtreamParser.parseLiveStreams(text("")).toList().isEmpty())
        assertTrue(XtreamParser.parseLiveStreams(text("false")).toList().isEmpty())
    }

    @Test
    fun `live streams parse fifty thousand entries quickly`() {
        val json =
            buildString {
                append('[')
                repeat(SYNTHETIC_COUNT) { index ->
                    if (index > 0) append(',')
                    append("{\"num\":$index,\"name\":\"Canal $index\",\"stream_id\":${index + 1},")
                    append("\"stream_icon\":\"https://example.com/$index.png\",\"epg_channel_id\":\"c$index\",")
                    append("\"category_id\":\"${index % 40}\",\"tv_archive\":0}")
                }
                append(']')
            }
        val started = System.nanoTime()
        val count = XtreamParser.parseLiveStreams(text(json)).count()
        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        assertEquals(SYNTHETIC_COUNT, count)
        assertTrue(elapsedMs < MAX_MS, "tardó $elapsedMs ms")
    }

    private companion object {
        const val SYNTHETIC_COUNT = 50_000
        const val MAX_MS = 5_000
        const val NANOS_PER_MILLI = 1_000_000
    }
}
