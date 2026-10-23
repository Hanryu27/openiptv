package io.github.hanryu27.openiptv.core.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import io.github.hanryu27.openiptv.core.data.network.DEFAULT_USER_AGENT
import io.github.hanryu27.openiptv.core.model.HEADER_USER_AGENT
import okhttp3.OkHttpClient

/**
 * Crea cada `MediaSource` con las cabeceras HTTP (User-Agent, Referer...) de su propio canal, de modo que
 * alcanzan a la lista de reproducción HLS o DASH y a todos sus segmentos (REQ-SRC-05). Además de HLS y MPEG-TS,
 * reproduce DASH (`.mpd`), RTSP y RTMP (`docs/formatos.md`, sección 4).
 */
internal class HeaderAwareMediaSourceFactory(
    private val context: Context,
    private val client: OkHttpClient,
) : MediaSource.Factory {
    private var drmSessionManagerProvider: DrmSessionManagerProvider? = null
    private var loadErrorHandlingPolicy: LoadErrorHandlingPolicy? = null

    private val extractors =
        DefaultExtractorsFactory()
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
            ).setConstantBitrateSeekingEnabled(true)

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory {
        this.drmSessionManagerProvider = drmSessionManagerProvider
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        this.loadErrorHandlingPolicy = loadErrorHandlingPolicy
        return this
    }

    override fun getSupportedTypes(): IntArray = DefaultMediaSourceFactory(context).supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val headers = HeaderExtras.read(mediaItem.mediaMetadata.extras)
        val dataSourceFactory =
            OkHttpDataSource
                .Factory(client)
                .setUserAgent(headers[HEADER_USER_AGENT] ?: DEFAULT_USER_AGENT)
                .setDefaultRequestProperties(headers - HEADER_USER_AGENT)
        // `DefaultDataSource` usa OkHttp para http(s) y el módulo RTMP para `rtmp://`; RTSP lleva su propio transporte.
        val delegate = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, dataSourceFactory), extractors)
        drmSessionManagerProvider?.let { delegate.setDrmSessionManagerProvider(it) }
        loadErrorHandlingPolicy?.let { delegate.setLoadErrorHandlingPolicy(it) }
        return delegate.createMediaSource(mediaItem)
    }
}
