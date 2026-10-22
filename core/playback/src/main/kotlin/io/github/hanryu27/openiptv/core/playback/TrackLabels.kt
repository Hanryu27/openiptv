package io.github.hanryu27.openiptv.core.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import io.github.hanryu27.openiptv.core.model.TrackOption
import java.util.Locale

private const val MONO = 1
private const val STEREO = 2

/** Pistas de [type] (audio o texto) de [tracks], con una etiqueta legible. Su id es `grupo:pista`. */
internal fun Tracks.options(
    context: Context,
    type: Int,
): List<TrackOption> {
    val groups = groups.withIndex().filter { it.value.type == type && it.value.isSupported }
    return groups.flatMap { (groupIndex, group) ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { trackIndex ->
            TrackOption(
                id = "$groupIndex:$trackIndex",
                label = label(context, group.getTrackFormat(trackIndex), ordinal = groupIndex + 1),
                selected = group.isTrackSelected(trackIndex),
            )
        }
    }
}

private fun label(
    context: Context,
    format: Format,
    ordinal: Int,
): String {
    val language =
        format.language
            ?.takeIf { it != C.LANGUAGE_UNDETERMINED }
            ?.let { Locale.forLanguageTag(it).displayLanguage.replaceFirstChar { c -> c.uppercase() } }
    val channels =
        when {
            format.channelCount == MONO -> context.getString(R.string.track_channels_mono)
            format.channelCount == STEREO -> context.getString(R.string.track_channels_stereo)
            format.channelCount > STEREO -> context.getString(R.string.track_channels_surround)
            else -> null
        }
    val parts = listOfNotNull(format.label ?: language, channels)
    return if (parts.isEmpty()) context.getString(R.string.track_unknown, ordinal) else parts.joinToString(" · ")
}
