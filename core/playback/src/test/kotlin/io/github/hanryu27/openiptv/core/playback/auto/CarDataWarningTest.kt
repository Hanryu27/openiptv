package io.github.hanryu27.openiptv.core.playback.auto

import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Aviso de consumo de datos en el coche (REQ-AUTO-05). */
class CarDataWarningTest {
    private var metered = true
    private var shown = false
    private val warning = CarDataWarning({ metered }, { shown }, { shown = true })

    @Test
    fun `the first play on mobile data warns once`() =
        runTest {
            assertTrue(warning.shouldWarn())
            assertTrue(shown)
            assertFalse(warning.shouldWarn())
        }

    @Test
    fun `on wifi there is no warning and it is kept for later`() =
        runTest {
            metered = false
            assertFalse(warning.shouldWarn())
            assertFalse(shown)

            metered = true
            assertTrue(warning.shouldWarn())
        }
}
