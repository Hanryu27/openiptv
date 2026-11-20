package io.github.hanryu27.openiptv.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ModelTest {
    @Test
    fun `stable key combines tvg-id and name, so quality variants are told apart`() {
        val fhd = stableKeyOf("eurosport1.es", "Eurosport 1 FHD", "http://a/1")
        val hd = stableKeyOf("eurosport1.es", "Eurosport 1 HD", "http://a/2")

        assertNotEquals(fhd, hd)
        assertTrue(fhd.startsWith("tvg:eurosport1.es|"))
    }

    @Test
    fun `stable key survives a change of url when there is a tvg-id`() {
        assertEquals(
            stableKeyOf("la1.es", "La 1", "http://a/token1"),
            stableKeyOf(" la1.es ", "La 1", "http://b/token2"),
        )
    }

    @Test
    fun `stable key falls back to a hash of name and url`() {
        val key = stableKeyOf(null, "La 1", "http://a/1")
        assertEquals(key, stableKeyOf("  ", "La 1", "http://a/1"))
        assertNotEquals(key, stableKeyOf(null, "La 1", "http://a/2"))
        assertNotEquals(key, stableKeyOf(null, "La 2", "http://a/1"))
    }

    @Test
    fun `normalization drops accents and case`() {
        assertEquals("canal + ñoño".replace("ñ", "n"), "Canal + Ñoño".normalizeForSearch())
        assertEquals("television", "Televisión".normalizeForSearch())
    }

    @Test
    fun `import errors round-trip through their encoded form`() {
        val errors =
            listOf(
                ImportError.InvalidUrl,
                ImportError.Unreachable,
                ImportError.LocalNetworkDenied,
                ImportError.Http(404),
                ImportError.FileUnavailable,
                ImportError.Empty,
                ImportError.NotPlaylist,
                ImportError.NotGuide,
                ImportError.NotXtream,
                ImportError.AuthFailed,
                ImportError.PasswordMissing,
                ImportError.AccountInactive("Expired"),
                ImportError.AccountInactive(null),
                ImportError.Unknown,
            )
        errors.forEach { assertEquals(it, ImportError.decode(it.encode())) }
    }
}
