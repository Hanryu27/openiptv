package io.github.hanryu27.openiptv.core.playback

import android.net.Uri
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.LocalNetworkDeniedException
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PlaybackLogicTest {
    private fun httpError(code: Int) =
        PlaybackException(
            "http $code",
            HttpDataSource.InvalidResponseCodeException(
                code,
                null,
                null,
                emptyMap(),
                DataSpec(Uri.parse("http://example.com/s")),
                ByteArray(0),
            ),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )

    private fun error(code: Int) = PlaybackException("error $code", null, code)

    @Test
    fun `reconnect policy waits 1, 3 and 8 seconds and then gives up`() {
        val policy = ReconnectPolicy()

        assertEquals(1_000L, policy.nextDelayMs())
        assertEquals(3_000L, policy.nextDelayMs())
        assertEquals(8_000L, policy.nextDelayMs())
        assertNull(policy.nextDelayMs())
        assertEquals(3, policy.attempts)

        policy.reset()
        assertEquals(0, policy.attempts)
        assertEquals(1_000L, policy.nextDelayMs())
    }

    @Test
    fun `http statuses map to distinct failures`() {
        assertEquals(PlaybackFailure.FORBIDDEN, FailureClassifier.classify(httpError(403)))
        assertEquals(PlaybackFailure.FORBIDDEN, FailureClassifier.classify(httpError(401)))
        assertEquals(PlaybackFailure.NOT_FOUND, FailureClassifier.classify(httpError(404)))
        assertEquals(PlaybackFailure.NOT_FOUND, FailureClassifier.classify(httpError(410)))
        assertEquals(PlaybackFailure.NETWORK, FailureClassifier.classify(httpError(503)))
    }

    @Test
    fun `a blocked local network connection is not a plain network error`() {
        val blocked =
            PlaybackException(
                "blocked",
                java.io.IOException(LocalNetworkDeniedException()),
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            )
        val failure = FailureClassifier.classify(blocked)
        assertEquals(PlaybackFailure.LOCAL_NETWORK, failure)
        assertFalse(FailureClassifier.isRetryable(failure))
    }

    @Test
    fun `network and format errors are told apart`() {
        assertEquals(
            PlaybackFailure.NETWORK,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)),
        )
        assertEquals(
            PlaybackFailure.NETWORK,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)),
        )
        // A connection dropped mid-stream surfaces as an unspecified IO error and must be retried.
        assertEquals(
            PlaybackFailure.NETWORK,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_IO_UNSPECIFIED)),
        )
        assertEquals(PlaybackFailure.NETWORK, FailureClassifier.classify(error(PlaybackException.ERROR_CODE_TIMEOUT)))
        assertEquals(
            PlaybackFailure.UNSUPPORTED_FORMAT,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)),
        )
        assertEquals(
            PlaybackFailure.UNSUPPORTED_FORMAT,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)),
        )
        assertEquals(
            PlaybackFailure.UNKNOWN,
            FailureClassifier.classify(error(PlaybackException.ERROR_CODE_UNSPECIFIED)),
        )
    }

    @Test
    fun `a stream no extractor recognizes is reported as no stream, not as an unsupported format`() {
        // The server answers 200 but sends nothing (or an error page), so every extractor's sniff fails.
        val error =
            PlaybackException(
                "Source error",
                UnrecognizedInputFormatException("None of the available extractors", Uri.parse("http://h/1.ts")),
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            )

        assertEquals(PlaybackFailure.NO_STREAM, FailureClassifier.classify(error))
        assertFalse(FailureClassifier.isRetryable(PlaybackFailure.NO_STREAM))
    }

    @Test
    fun `only network failures are retried`() {
        assertTrue(FailureClassifier.isRetryable(PlaybackFailure.NETWORK))
        PlaybackFailure.entries
            .filter { it != PlaybackFailure.NETWORK }
            .forEach { assertFalse(FailureClassifier.isRetryable(it), "$it") }
    }

    private val channel =
        Channel(
            id = 7,
            sourceId = 1,
            streamUrl = "http://h/live/7.ts",
            name = "Canal 7",
            logoUrl = "http://h/logo.png",
            headers = mapOf("Referer" to "http://channel/"),
            stableKey = "k",
        )

    private val source =
        Source(
            id = 1,
            type = SourceType.M3U_URL,
            name = "S",
            location = "http://l",
            userAgent = "SourceAgent",
            referer = "http://source/",
            refreshInterval = RefreshInterval.OFF,
        )

    @Test
    fun `channel headers override source headers`() {
        val headers = ChannelMediaItems.headersFor(channel, source)

        assertEquals(mapOf("User-Agent" to "SourceAgent", "Referer" to "http://channel/"), headers)
        assertEquals(mapOf("Referer" to "http://channel/"), ChannelMediaItems.headersFor(channel, null))
    }

    @Test
    fun `playable item carries the url, the metadata and the headers`() {
        val item = ChannelMediaItems.playable(channel, source)

        assertEquals("7", item.mediaId)
        assertEquals("http://h/live/7.ts", item.localConfiguration?.uri.toString())
        assertEquals("Canal 7", item.mediaMetadata.title)
        assertEquals("http://h/logo.png", item.mediaMetadata.artworkUri.toString())
        assertEquals(
            mapOf("User-Agent" to "SourceAgent", "Referer" to "http://channel/"),
            HeaderExtras.read(item.mediaMetadata.extras),
        )
    }

    @Test
    fun `request item exposes no stream url`() {
        val item = ChannelMediaItems.request(channel)

        assertEquals("7", item.mediaId)
        assertNull(item.localConfiguration)
    }

    @Test
    fun `m3u8 urls are flagged as hls even with query strings`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, ChannelMediaItems.mimeTypeFor("http://h/a/index.m3u8"))
        assertEquals(MimeTypes.APPLICATION_M3U8, ChannelMediaItems.mimeTypeFor("http://h/a/index.M3U8?token=x"))
        assertNull(ChannelMediaItems.mimeTypeFor("http://h/live/7.ts"))
        assertNull(ChannelMediaItems.mimeTypeFor("http://h/stream?ext=m3u8"))
    }

    @Test
    fun `session extras round trip`() {
        val extras = SessionExtras.create(2, PlaybackFailure.NOT_FOUND)

        assertEquals(2, SessionExtras.reconnectAttempt(extras))
        assertEquals(PlaybackFailure.NOT_FOUND, SessionExtras.failure(extras))
        assertNull(SessionExtras.failure(SessionExtras.create(0, null)))
        assertEquals(0, SessionExtras.reconnectAttempt(null))
    }
}
