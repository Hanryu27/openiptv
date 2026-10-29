package io.github.hanryu27.openiptv.core.playback

import io.github.hanryu27.openiptv.core.model.Channel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** El coche y la notificación muestran el canal y, debajo, el programa que se emite (REQ-AUTO-03). */
@RunWith(RobolectricTestRunner::class)
class ProgrammeMetadataTest {
    private val playable =
        ChannelMediaItems.playable(
            Channel(id = 5, sourceId = 1, streamUrl = "http://h/5.m3u8", name = "La 1", stableKey = "k"),
            null,
        )

    @Test
    fun `the programme goes under the channel name and keeps the stream as it was`() {
        val item = ChannelMediaItems.withProgramme(playable, "Telediario")

        assertEquals("La 1", item.mediaMetadata.title.toString())
        assertEquals("Telediario", item.mediaMetadata.artist.toString())
        assertEquals("Telediario", item.mediaMetadata.subtitle.toString())
        assertEquals(playable.localConfiguration, item.localConfiguration)
        assertEquals(playable.mediaId, item.mediaId)
    }

    @Test
    fun `without a programme the subtitle is cleared`() {
        val item = ChannelMediaItems.withProgramme(ChannelMediaItems.withProgramme(playable, "Telediario"), null)

        assertNull(item.mediaMetadata.artist)
        assertNull(item.mediaMetadata.subtitle)
    }
}
