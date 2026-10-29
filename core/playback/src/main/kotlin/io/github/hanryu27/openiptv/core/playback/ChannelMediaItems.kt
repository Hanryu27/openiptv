package io.github.hanryu27.openiptv.core.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.HEADER_REFERER
import io.github.hanryu27.openiptv.core.model.HEADER_USER_AGENT
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.VodRequest

/** Conversión entre canales y `MediaItem`. */
object ChannelMediaItems {
    /**
     * Elemento ligero que envía la UI: solo el id y el título. El servicio lo completa con la URL y las
     * cabeceras (`MediaSession.Callback.onAddMediaItems`), de modo que la UI nunca maneja URLs de stream.
     */
    fun request(channel: Channel): MediaItem =
        MediaItem
            .Builder()
            .setMediaId(channel.id.toString())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
            .build()

    /** Lo mismo para una película o un episodio: solo su `mediaId` y los datos que se muestran. */
    fun request(vod: VodRequest): MediaItem =
        MediaItem
            .Builder()
            .setMediaId(vod.mediaId)
            .setMediaMetadata(
                MediaMetadata
                    .Builder()
                    .setTitle(vod.title)
                    .setArtworkUri(vod.artworkUrl?.toUri())
                    .build(),
            ).build()

    /** Lo mismo para un programa pasado (catch-up): su `mediaId` y los datos que se muestran. */
    fun request(catchup: CatchupRequest): MediaItem =
        MediaItem
            .Builder()
            .setMediaId(catchup.mediaId)
            .setMediaMetadata(
                MediaMetadata
                    .Builder()
                    .setTitle(catchup.title)
                    .setArtworkUri(catchup.artworkUrl?.toUri())
                    .build(),
            ).build()

    /**
     * Elemento reproducible de una película, un episodio o un programa pasado, con la [url] ya resuelta y las
     * cabeceras de [source] (y las propias del canal, si las tiene, que mandan).
     */
    fun playable(
        request: MediaItem,
        url: String,
        source: Source?,
        channelHeaders: Map<String, String> = emptyMap(),
    ): MediaItem {
        val extras = Bundle()
        HeaderExtras.put(extras, headersFor(source) + channelHeaders)
        val metadata =
            request.mediaMetadata
                .buildUpon()
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(extras)
                .build()
        return request
            .buildUpon()
            .setUri(url)
            .setMimeType(mimeTypeFor(url))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun headersFor(source: Source?): Map<String, String> =
        buildMap {
            source?.userAgent?.let { put(HEADER_USER_AGENT, it) }
            source?.referer?.let { put(HEADER_REFERER, it) }
        }

    /** Elemento reproducible: URL, metadatos para la notificación y cabeceras HTTP. */
    fun playable(
        channel: Channel,
        source: Source?,
    ): MediaItem {
        val extras = Bundle()
        HeaderExtras.put(extras, headersFor(channel, source))
        val metadata =
            MediaMetadata
                .Builder()
                .setTitle(channel.name)
                .setStation(channel.name)
                .setArtworkUri(channel.logoUrl?.toUri())
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(extras)
                .build()
        return MediaItem
            .Builder()
            .setMediaId(channel.id.toString())
            .setUri(channel.streamUrl)
            .setMimeType(mimeTypeFor(channel.streamUrl))
            .setMediaMetadata(metadata)
            .build()
    }

    /**
     * El mismo elemento con el programa que se emite ahora como artista y subtítulo, que es lo que muestran Android
     * Auto y la notificación bajo el nombre del canal (REQ-AUTO-03). `null` lo quita.
     */
    fun withProgramme(
        item: MediaItem,
        programme: String?,
    ): MediaItem =
        item
            .buildUpon()
            .setMediaMetadata(
                item.mediaMetadata
                    .buildUpon()
                    .setArtist(programme)
                    .setSubtitle(programme)
                    .build(),
            ).build()

    /** Las cabeceras del canal tienen prioridad sobre las de la fuente (REQ-SRC-05). */
    fun headersFor(
        channel: Channel,
        source: Source?,
    ): Map<String, String> =
        buildMap {
            source?.userAgent?.let { put(HEADER_USER_AGENT, it) }
            source?.referer?.let { put(HEADER_REFERER, it) }
            putAll(channel.headers)
        }

    /**
     * ExoPlayer deduce HLS y DASH por la extensión; esto cubre URLs con `.m3u8` o `.mpd` seguido de más ruta o
     * parámetros. RTSP y RTMP se reconocen por su esquema.
     */
    fun mimeTypeFor(url: String): String? {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }
}
