package io.github.hanryu27.openiptv.core.playback

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El servicio está exportado (REQ-AUTO-01): solo la app y los controladores de confianza pueden conectarse. */
class ControllerPolicyTest {
    private val own = "io.github.hanryu27.openiptv"

    @Test
    fun `the app itself and trusted system controllers are accepted`() {
        assertTrue(ControllerPolicy.accepts(own, own, isTrusted = false))
        assertTrue(ControllerPolicy.accepts("com.google.android.projection.gearhead", own, isTrusted = true))
        assertTrue(ControllerPolicy.accepts("com.android.systemui", own, isTrusted = true))
    }

    @Test
    fun `any other app is rejected, even if it claims to be Android Auto`() {
        assertFalse(ControllerPolicy.accepts("com.example.other", own, isTrusted = false))
        assertFalse(ControllerPolicy.accepts("com.google.android.projection.gearhead", own, isTrusted = false))
    }

    @Test
    fun `android auto and automotive are recognised as the car`() {
        assertTrue(ControllerPolicy.isCar("com.google.android.projection.gearhead"))
        assertTrue(ControllerPolicy.isCar("com.android.car.media"))
        assertFalse(ControllerPolicy.isCar(own))
        assertFalse(ControllerPolicy.isCar("com.android.systemui"))
    }
}
