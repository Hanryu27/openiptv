package io.github.hanryu27.openiptv.core.playback.auto

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** En el coche nunca se dibuja vídeo, y al salir se deja como estaba (REQ-AUTO-03). */
class CarAudioOnlyTest {
    private var videoDisabled = false
    private val audioOnly = CarAudioOnly({ videoDisabled }, { videoDisabled = it })

    @Test
    fun `connecting a car turns video off and the last one leaving turns it back on`() {
        audioOnly.onCarConnected("auto")
        assertTrue(videoDisabled)
        audioOnly.onCarConnected("dhu")
        audioOnly.onCarDisconnected("auto")
        assertTrue(videoDisabled, "another car is still connected")
        audioOnly.onCarDisconnected("dhu")
        assertFalse(videoDisabled)
        assertFalse(audioOnly.carConnected)
    }

    @Test
    fun `audio-only chosen on the phone stays on after the car leaves`() {
        videoDisabled = true
        audioOnly.onCarConnected("auto")
        audioOnly.onCarDisconnected("auto")
        assertTrue(videoDisabled)
    }

    @Test
    fun `a controller that was never connected changes nothing`() {
        audioOnly.onCarDisconnected("auto")
        assertFalse(videoDisabled)
    }
}
