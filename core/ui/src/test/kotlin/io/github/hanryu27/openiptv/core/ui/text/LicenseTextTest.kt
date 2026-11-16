package io.github.hanryu27.openiptv.core.ui.text

import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary
import io.github.hanryu27.openiptv.core.model.OpenSourceLicense
import org.junit.Test
import kotlin.test.assertEquals

class LicenseTextTest {
    @Test
    fun `lines of a paragraph are joined and paragraphs are kept`() {
        val text =
            "   Apache License\n   Version 2.0\n\n  1. Definitions.\n\n" +
                "      \"License\" shall mean\n      the terms.\n"
        assertEquals(
            "Apache License Version 2.0\n\n1. Definitions.\n\n\"License\" shall mean the terms.",
            text.reflowParagraphs(),
        )
    }

    @Test
    fun `a library shows its license text, or where to read it, and names each license when it has several`() {
        val fullTextAt = "Full text: %1\$s"
        val apache = OpenSourceLicense("Apache-2.0", "https://a", "Apache text")
        val epl = OpenSourceLicense("EPL-2.0", "https://e", null)

        assertEquals("Apache text", OpenSourceLibrary("x:y", "Y", null, null, listOf(apache)).licenseText(fullTextAt))
        assertEquals(
            "Apache-2.0\n\nApache text\n\nEPL-2.0\n\nFull text: https://e",
            OpenSourceLibrary("x:y", "Y", null, null, listOf(apache, epl)).licenseText(fullTextAt),
        )
    }
}
