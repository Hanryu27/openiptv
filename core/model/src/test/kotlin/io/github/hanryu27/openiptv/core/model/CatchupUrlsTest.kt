package io.github.hanryu27.openiptv.core.model

import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatchupUrlsTest {
    /** 2026-10-22 18:30:00 UTC, un programa de una hora que acabó hace 30 minutos. */
    private val start = Instant.parse("2026-10-22T18:30:00Z").toEpochMilli()
    private val stop = start + TimeUnit.HOURS.toMillis(1)
    private val now = stop + TimeUnit.MINUTES.toMillis(30)

    private val window = CatchupWindow(start, stop, now)
    private val startSeconds = start / 1000
    private val nowSeconds = now / 1000

    private fun build(
        type: String?,
        live: String = "http://h:8080/live/u/p/123.m3u8",
        template: String? = null,
    ) = CatchupUrls.build(type, live, template, window)

    @Test
    fun `default type fills the whole template`() {
        val template =
            "http://h/archive/{Y}{m}{d}/{H}-{M}-{S}/?s=\${start}&e=\${end}&d=\${duration}&o=\${offset}&t=\${timestamp}"
        val expected =
            "http://h/archive/20261022/18-30-00/?s=$startSeconds&e=${startSeconds + 3600}&d=3600" +
                "&o=${nowSeconds - startSeconds}&t=$nowSeconds"

        assertEquals(expected, build("default", template = template))
        assertEquals(
            "http://h/x?u=$startSeconds&l=$nowSeconds&m=60",
            build("default", template = "http://h/x?u={utc}&l={lutc}&m={duration:60}"),
        )
        assertNull(build("default"), "sin plantilla no hay URL")
    }

    @Test
    fun `append adds the template to the live URL`() {
        assertEquals(
            "http://h:8080/live/u/p/123.m3u8?utc=$startSeconds&lutc=$nowSeconds",
            build("append", template = "?utc={utc}&lutc={lutc}"),
        )
        assertNull(build("append", template = " "))
    }

    @Test
    fun `shift adds utc and lutc, joining with an ampersand when the URL already has a query`() {
        assertEquals("http://h/1.m3u8?utc=$startSeconds&lutc=$nowSeconds", build("shift", live = "http://h/1.m3u8"))
        assertEquals(
            "http://h/1.m3u8?k=v&utc=$startSeconds&lutc=$nowSeconds",
            build("shift", live = "http://h/1.m3u8?k=v"),
        )
    }

    @Test
    fun `flussonic rewrites the last segment for HLS and MPEG-TS`() {
        assertEquals(
            "http://h:80/ch1/index-$startSeconds-3600.m3u8?token=a",
            build("flussonic", live = "http://h:80/ch1/index.m3u8?token=a"),
        )
        assertEquals("http://h/ch1/archive-$startSeconds-3600.ts", build("fs", live = "http://h/ch1/mpegts"))
        assertEquals("http://h/ch1/archive-$startSeconds-3600.ts", build("flussonic-ts", live = "http://h/ch1/live.ts"))
        assertNull(build("flussonic", live = "http://h/ch1/video"))
    }

    @Test
    fun `xc turns a live Xtream URL into a timeshift one`() {
        assertEquals(
            "http://h:8080/timeshift/u/p/60/2026-10-22:18-30/123.ts",
            build("xc", live = "http://h:8080/live/u/p/123.m3u8"),
        )
        assertEquals("http://h/timeshift/u/p/60/2026-10-22:18-30/9.ts", build("xc", live = "http://h/u/p/9"))
        assertNull(build("xc", live = "http://h/stream.m3u8"))
    }

    @Test
    fun `xtream timeshift uses the server time zone for the start`() {
        val madrid =
            CatchupUrls.xtreamTimeshift(
                "http://h:80/",
                "u" to "p",
                77,
                window,
                ZoneId.of("Europe/Madrid"),
            )
        val utc = CatchupUrls.xtreamTimeshift("http://h:80", "u" to "p", 77, window, ZoneId.of("UTC"))

        // El 22 de octubre Madrid está en horario de verano (CEST, UTC+2).
        assertEquals("http://h:80/timeshift/u/p/60/2026-10-22:20-30/77.ts", madrid)
        assertEquals("http://h:80/timeshift/u/p/60/2026-10-22:18-30/77.ts", utc)
    }

    @Test
    fun `unknown types give nothing and are not supported`() {
        assertNull(build("vod"))
        assertNull(build(null))
        assertFalse(CatchupUrls.supports("vod"))
        assertFalse(CatchupUrls.supports(null))
        assertTrue(CatchupUrls.supports(" Append "))
        assertTrue(CatchupUrls.supports("xtream"))
    }

    @Test
    fun `a programme is available if it has started and is inside the archive`() {
        val day = TimeUnit.DAYS.toMillis(1)

        assertTrue(CatchupUrls.isAvailable("xtream", 3, now - 2 * day, now))
        assertFalse(CatchupUrls.isAvailable("xtream", 3, now - 4 * day, now))
        assertTrue(
            CatchupUrls.isAvailable("append", null, now - 10_000, now),
            "en curso se puede ver desde el principio",
        )
        assertFalse(CatchupUrls.isAvailable("append", null, now + 10_000, now), "uno futuro no")
        assertFalse(CatchupUrls.isAvailable("append", null, now - 2 * day, now), "sin días declarados, un día")
        assertFalse(CatchupUrls.isAvailable(null, 7, now - 1000, now))
        assertFalse(CatchupUrls.isAvailable("vod", 7, now - 1000, now))
    }
}
