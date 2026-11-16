package io.github.hanryu27.openiptv.about

import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary
import io.github.hanryu27.openiptv.core.model.OpenSourceLicense
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La pantalla «Acerca de» (D51) muestra el texto de cada licencia y las librerías que no vienen de Maven. */
class AboutLibrariesTest {
    @Test
    fun `apache-2-0 without text gets the text of LICENSE`() {
        assertEquals("Apache text", licenseText(null, "Apache-2.0", "Apache text"))
        assertEquals("Apache text", licenseText("  ", "Apache-2.0", "Apache text"))
    }

    @Test
    fun `other licenses keep their own text or have none`() {
        assertEquals("MIT text", licenseText("MIT text", "MIT", "Apache text"))
        assertNull(licenseText(null, "EPL-2.0", "Apache text"))
    }

    @Test
    fun `libraries with the same name become one entry with their versions and licenses, sorted by name`() {
        val apache = OpenSourceLicense("Apache-2.0", null, "a")
        val mit = OpenSourceLicense("MIT", null, "m")
        val merged =
            mergeSameName(
                listOf(
                    OpenSourceLibrary("ch.acra:acra-dialog", "ACRA", "5.14.2", null, listOf(apache)),
                    OpenSourceLibrary("androidx.compose.ui:ui", "Compose UI", "1.10.0", null, listOf(apache)),
                    OpenSourceLibrary("ch.acra:acra-core", "ACRA", "5.14.2", null, listOf(apache, mit)),
                    OpenSourceLibrary("org.jetbrains.compose.ui:ui", "Compose UI", "1.9.0", null, listOf(apache)),
                ),
            )

        assertEquals(listOf("ACRA", "Compose UI"), merged.map { it.name })
        assertEquals(listOf("5.14.2", "1.10.0, 1.9.0"), merged.map { it.version })
        assertEquals(listOf("Apache-2.0", "MIT"), merged.first().licenses.map { it.name })
    }

    @Test
    fun `every library added by hand uses a license that has its full text`() {
        val licenses = configFiles("licenses")
        licenses.forEach { assertTrue(it.text("content").length > 500, "${it["hash"]} has no text") }
        val known = licenses.map { it.text("hash") } + "Apache-2.0"
        val libraries = configFiles("libraries")

        assertEquals(
            setOf("FFmpeg", "librtmp (RTMPDump)", "LibRtmp-Client-for-Android", "Media3 FFmpeg decoder extension"),
            libraries.map { it.text("name") }.toSet(),
        )
        libraries.flatMap { it.getValue("licenses").jsonArray.map { id -> id.jsonPrimitive.content } }.forEach {
            assertTrue(it in known, "$it has no license file")
        }
    }

    private fun configFiles(dir: String) =
        File("aboutlibraries/$dir").listFiles()!!.map { Json.parseToJsonElement(it.readText()).jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
}
