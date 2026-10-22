package io.github.hanryu27.openiptv.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ModelTest {
    @Test
    fun `stable key uses tvg-id when present`() {
        assertEquals("tvg:la1.es", stableKeyOf("la1.es", "La 1", "http://a/1"))
        assertEquals(stableKeyOf("la1.es", "La 1", "http://a/1"), stableKeyOf("la1.es", "La 1 HD", "http://b/2"))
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
                ImportError.Http(404),
                ImportError.FileUnavailable,
                ImportError.Empty,
                ImportError.NotPlaylist,
                ImportError.Unknown,
            )
        errors.forEach { assertEquals(it, ImportError.decode(it.encode())) }
    }
}
