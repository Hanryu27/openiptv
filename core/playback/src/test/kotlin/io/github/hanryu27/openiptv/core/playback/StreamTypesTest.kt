package io.github.hanryu27.openiptv.core.playback

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import okhttp3.OkHttpClient
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Qué `MediaSource` se crea para cada tipo de stream de `docs/formatos.md`, sección 4. */
@RunWith(RobolectricTestRunner::class)
class StreamTypesTest {
    private val factory = HeaderAwareMediaSourceFactory(RuntimeEnvironment.getApplication(), OkHttpClient())

    private fun item(url: String): MediaItem =
        MediaItem
            .Builder()
            .setUri(url)
            .setMimeType(ChannelMediaItems.mimeTypeFor(url))
            .setMediaMetadata(MediaMetadata.Builder().setExtras(Bundle()).build())
            .build()

    @Test
    fun `mime types are inferred from the path and ignore the query`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, ChannelMediaItems.mimeTypeFor("http://h/live/1.m3u8?token=a"))
        assertEquals(MimeTypes.APPLICATION_M3U8, ChannelMediaItems.mimeTypeFor("http://h/LIVE.M3U8"))
        assertEquals(MimeTypes.APPLICATION_MPD, ChannelMediaItems.mimeTypeFor("https://h/dash/manifest.mpd?x=1"))
        assertNull(ChannelMediaItems.mimeTypeFor("http://h/stream.ts"))
        assertNull(ChannelMediaItems.mimeTypeFor("rtsp://h/stream"))
        assertNull(ChannelMediaItems.mimeTypeFor("http://h/radio.mp3"))
    }

    @Test
    fun `HLS, DASH and RTSP get their own media source`() {
        assertIs<HlsMediaSource>(factory.createMediaSource(item("http://h/a.m3u8")))
        assertIs<DashMediaSource>(factory.createMediaSource(item("http://h/a.mpd")))
        assertIs<RtspMediaSource>(factory.createMediaSource(item("rtsp://h:554/stream1")))
    }

    @Test
    fun `MPEG-TS, MP3 and RTMP use the progressive source`() {
        assertIs<ProgressiveMediaSource>(factory.createMediaSource(item("http://h/stream.ts")))
        assertIs<ProgressiveMediaSource>(factory.createMediaSource(item("http://h:8000/radio.mp3")))
        assertIs<ProgressiveMediaSource>(factory.createMediaSource(item("rtmp://h/live/stream")))
    }
}
