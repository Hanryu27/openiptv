package io.github.hanryu27.openiptv.core.playback

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueueWindowTest {
    private val channels = (0 until 1_000).toList()

    /** Simula la cola del reproductor: aplica las diferencias igual que lo hace el controlador. */
    private class Player(
        initial: List<Int>,
        var index: Int,
    ) {
        val items = initial.toMutableList()

        fun apply(slide: Slide<Int>) {
            if (slide.prepend.isNotEmpty()) {
                items.addAll(0, slide.prepend)
                index += slide.prepend.size
            }
            items.addAll(slide.append)
            repeat(slide.removeFirst) { items.removeAt(0) }
            index -= slide.removeFirst
            repeat(slide.removeLast) { items.removeAt(items.lastIndex) }
        }

        val current get() = items[index]
    }

    @Test
    fun `a short list is loaded whole and never slides`() {
        val window = QueueWindow((0 until 50).toList())

        assertEquals((0 until 50).toList(), window.open(30))
        assertNull(window.slide(30))
        assertNull(window.slide(49))
    }

    @Test
    fun `opens a window of 201 channels centred on the chosen one`() {
        val window = QueueWindow(channels)

        val items = window.open(500)

        assertEquals(201, items.size)
        assertEquals(400, items.first())
        assertEquals(600, items.last())
        assertEquals(100, window.windowIndexOf(500))
        assertEquals(500, window.fullIndexOf(100))
    }

    @Test
    fun `the window is clamped at the ends of the list`() {
        val window = QueueWindow(channels)

        assertEquals((0..100).toList(), window.open(0))
        assertEquals((899..999).toList(), window.open(999))
    }

    @Test
    fun `walking forward through the whole list never loses the next or previous channel`() {
        val window = QueueWindow(channels)
        val player = Player(window.open(0), 0)

        for (expected in 0 until 1_000) {
            assertEquals(expected, player.current, "at $expected")
            if (expected >
                0
            ) {
                assertEquals(
                    expected - 1,
                    player.items[player.index - 1].takeIf { player.index > 0 } ?: -1,
                    "previous at $expected",
                )
            }
            if (expected < 999) assertEquals(expected + 1, player.items[player.index + 1], "next at $expected")
            if (expected < 999) {
                player.index++
                window.slide(player.index)?.let(player::apply)
            }
            assertTrue(player.items.size <= 201, "window too large at $expected: ${player.items.size}")
        }
    }

    @Test
    fun `walking backward through the whole list works too`() {
        val window = QueueWindow(channels)
        val player = Player(window.open(999), window.windowIndexOf(999))

        for (expected in 999 downTo 0) {
            assertEquals(expected, player.current, "at $expected")
            if (expected > 0) assertEquals(expected - 1, player.items[player.index - 1], "previous at $expected")
            if (expected > 0) {
                player.index--
                window.slide(player.index)?.let(player::apply)
            }
            assertTrue(player.items.size <= 201, "window too large at $expected: ${player.items.size}")
        }
    }

    @Test
    fun `the current channel is never dropped when jumping to the edge`() {
        val window = QueueWindow(channels)
        val player = Player(window.open(500), 100)

        // Jump 95 channels ahead at once, e.g. fast zapping, then let the window catch up.
        player.index += 95
        val slide = assertNotNull(window.slide(player.index))
        val before = player.current
        player.apply(slide)

        assertEquals(before, player.current)
        assertEquals(595, window.fullIndexOf(player.index))
    }
}
