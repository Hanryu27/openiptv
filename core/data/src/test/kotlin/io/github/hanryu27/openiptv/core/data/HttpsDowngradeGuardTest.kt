package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.network.HttpsDowngradeGuard
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HttpsDowngradeGuardTest {
    private val https = "https://example.com/list.m3u".toHttpUrl()
    private val http = "http://example.com/list.m3u".toHttpUrl()

    @Test
    fun `an https request redirected to http is a downgrade`() {
        assertTrue(HttpsDowngradeGuard.isDowngrade(https, "http://evil.example/list.m3u"))
        // Protocol-relative and relative locations resolve against the request.
        assertFalse(HttpsDowngradeGuard.isDowngrade(https, "//other.example/list.m3u"))
        assertFalse(HttpsDowngradeGuard.isDowngrade(https, "/other/list.m3u"))
    }

    @Test
    fun `redirects that keep or raise security are allowed`() {
        assertFalse(HttpsDowngradeGuard.isDowngrade(https, "https://cdn.example/list.m3u"))
        assertFalse(HttpsDowngradeGuard.isDowngrade(http, "https://example.com/list.m3u"))
        assertFalse(HttpsDowngradeGuard.isDowngrade(http, "http://other.example/list.m3u"))
    }

    @Test
    fun `a missing or malformed location is not a downgrade`() {
        assertFalse(HttpsDowngradeGuard.isDowngrade(https, null))
        assertFalse(HttpsDowngradeGuard.isDowngrade(https, "http://["))
    }
}
