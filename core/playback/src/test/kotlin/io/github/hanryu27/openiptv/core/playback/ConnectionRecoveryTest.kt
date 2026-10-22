package io.github.hanryu27.openiptv.core.playback

import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectionRecoveryTest {
    private val scheduled = mutableListOf<Pair<Long, () -> Unit>>()
    private val published = mutableListOf<Pair<Int, PlaybackFailure?>>()
    private var retries = 0
    private var cancels = 0

    private val recovery =
        ConnectionRecovery(
            policy = ReconnectPolicy(),
            schedule = { delay, action -> scheduled += delay to action },
            cancelScheduled = {
                cancels++
                scheduled.clear()
            },
            retry = { retries++ },
            publish = { attempt, failure -> published += attempt to failure },
        )

    /** Ejecuta el reintento programado, como haría el `Handler` pasado el tiempo. */
    private fun fireScheduled() = scheduled.removeAt(0).second()

    @Test
    fun `a network error is retried three times with growing waits and then reported`() {
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(1_000L, scheduled.last().first)
        fireScheduled()
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(3_000L, scheduled.last().first)
        fireScheduled()
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(8_000L, scheduled.last().first)
        fireScheduled()
        recovery.onError(PlaybackFailure.NETWORK)

        assertEquals(3, retries)
        assertTrue(scheduled.isEmpty(), "no fourth retry")
        assertEquals(
            listOf<Pair<Int, PlaybackFailure?>>(1 to null, 2 to null, 3 to null, 0 to PlaybackFailure.NETWORK),
            published,
        )
    }

    @Test
    fun `errors that waiting cannot fix are reported at once`() {
        listOf(
            PlaybackFailure.FORBIDDEN,
            PlaybackFailure.NOT_FOUND,
            PlaybackFailure.UNSUPPORTED_FORMAT,
            PlaybackFailure.UNKNOWN,
        ).forEach { failure ->
            published.clear()
            recovery.onError(failure)
            assertEquals(0 to failure, published.single())
        }
        assertTrue(scheduled.isEmpty())
        assertEquals(0, retries)
    }

    @Test
    fun `recovering resets the attempts and clears the error`() {
        recovery.onError(PlaybackFailure.NETWORK)
        fireScheduled()
        recovery.onError(PlaybackFailure.NETWORK)
        fireScheduled()

        recovery.onReady()
        assertEquals(0 to null, published.last())

        // After a successful reconnection the full budget is available again.
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(1_000L, scheduled.last().first)
        assertEquals(1 to null, published.last())
    }

    @Test
    fun `zapping cancels a pending retry and starts over`() {
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(1, scheduled.size)

        recovery.onItemChanged()

        assertTrue(scheduled.isEmpty())
        assertEquals(1, cancels)
        assertEquals(0 to null, published.last())
        recovery.onError(PlaybackFailure.NETWORK)
        assertEquals(1_000L, scheduled.last().first)
        assertNull(published.last().second)
    }
}
