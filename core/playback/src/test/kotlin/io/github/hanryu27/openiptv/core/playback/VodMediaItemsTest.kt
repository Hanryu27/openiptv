package io.github.hanryu27.openiptv.core.playback

import androidx.media3.common.MimeTypes
import io.github.hanryu27.openiptv.core.model.HEADER_REFERER
import io.github.hanryu27.openiptv.core.model.HEADER_USER_AGENT
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.VodKind
import io.github.hanryu27.openiptv.core.model.VodRequest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Los elementos de película y episodio que viajan entre la UI y el servicio: solo ids, nunca la URL. */
@RunWith(RobolectricTestRunner::class)
class VodMediaItemsTest {
    private val request = VodRequest(3, VodKind.EPISODE, 7001, "mkv", "Primero", "https://example.com/e.jpg")

    @Test
    fun `the request carries the id and the display data but no URL`() {
        val item = ChannelMediaItems.request(request)

        assertEquals("vod:EPISODE:3:7001:mkv", item.mediaId)
        assertEquals("Primero", item.mediaMetadata.title)
        assertEquals("https://example.com/e.jpg", item.mediaMetadata.artworkUri.toString())
        assertNull(item.localConfiguration)
    }

    @Test
    fun `the service completes it with the resolved URL and the source headers`() {
        val source =
            Source(
                id = 3,
                type = SourceType.XTREAM,
                name = "x",
                location = "http://h",
                userAgent = "Agente/1",
                referer = "https://r/",
                refreshInterval = RefreshInterval.OFF,
            )

        val item =
            ChannelMediaItems.playable(
                ChannelMediaItems.request(request),
                "http://h/series/u/p/7001.mkv",
                source,
            )

        assertEquals("vod:EPISODE:3:7001:mkv", item.mediaId)
        assertEquals("http://h/series/u/p/7001.mkv", item.localConfiguration?.uri.toString())
        assertEquals("Primero", item.mediaMetadata.title)
        assertEquals(
            mapOf(HEADER_USER_AGENT to "Agente/1", HEADER_REFERER to "https://r/"),
            HeaderExtras.read(item.mediaMetadata.extras),
        )
    }

    @Test
    fun `an m3u8 movie URL gets the HLS mime type`() {
        val item = ChannelMediaItems.playable(ChannelMediaItems.request(request), "http://h/movie/u/p/1.m3u8", null)

        assertEquals(MimeTypes.APPLICATION_M3U8, item.localConfiguration?.mimeType)
    }
}
