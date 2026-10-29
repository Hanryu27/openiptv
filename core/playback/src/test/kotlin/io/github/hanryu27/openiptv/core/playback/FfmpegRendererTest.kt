package io.github.hanryu27.openiptv.core.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertTrue

/**
 * La extensión FFmpeg (F4d) se engancha sola: `DefaultRenderersFactory` carga `FfmpegAudioRenderer` por reflexión si
 * el módulo `:decoder-ffmpeg` va en la app. Sin la librería nativa el renderizador no admite ningún formato y el
 * reproductor usa los decodificadores del dispositivo; con ella, decodifica AC3, E-AC3 y MP2 como respaldo.
 */
@RunWith(RobolectricTestRunner::class)
class FfmpegRendererTest {
    @Test
    fun `the factory used by the service adds the FFmpeg audio renderer after the device ones`() {
        val factory =
            DefaultRenderersFactory(RuntimeEnvironment.getApplication())
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)

        val names =
            factory
                .createRenderers(
                    Handler(Looper.getMainLooper()),
                    object : VideoRendererEventListener {},
                    object : AudioRendererEventListener {},
                    TextOutput { },
                    MetadataOutput { },
                ).map { it.javaClass.simpleName }

        assertTrue("FfmpegAudioRenderer" in names, "renderers: $names")
        // Como respaldo: el renderizador de audio del dispositivo va antes.
        assertTrue(names.indexOf("MediaCodecAudioRenderer") < names.indexOf("FfmpegAudioRenderer"), "renderers: $names")
    }
}
