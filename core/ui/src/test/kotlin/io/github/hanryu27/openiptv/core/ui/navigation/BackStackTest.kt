package io.github.hanryu27.openiptv.core.ui.navigation

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackStackTest {
    @Test
    fun `pops the top screen`() {
        val stack = mutableListOf("home", "player")

        assertTrue(stack.popKeepingRoot())

        assertEquals(listOf("home"), stack)
    }

    @Test
    fun `never empties the stack, however many times it is asked`() {
        // The player screen used to close itself twice (back button + "nothing queued"), popping the home too.
        val stack = mutableListOf("home", "player")

        stack.popKeepingRoot()
        assertFalse(stack.popKeepingRoot())
        assertFalse(stack.popKeepingRoot())

        assertEquals(listOf("home"), stack)
    }
}
