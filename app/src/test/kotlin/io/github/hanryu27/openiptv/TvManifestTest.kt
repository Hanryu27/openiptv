package io.github.hanryu27.openiptv

import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Protege REQ-TV-01: la app aparece en el lanzador de Google TV con su banner de 320×180. */
class TvManifestTest {
    private val manifest =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
            .documentElement

    private fun NodeList.elements(): List<Element> = (0 until length).map { item(it) as Element }

    private fun Element.attr(name: String): String = getAttributeNS(ANDROID, name)

    @Test
    fun `touchscreen and leanback are optional so one APK serves phones and TVs`() {
        val features =
            manifest.getElementsByTagName("uses-feature").elements().associate {
                it.attr("name") to
                    it.attr("required")
            }

        assertEquals("false", features["android.hardware.touchscreen"])
        assertEquals("false", features["android.software.leanback"])
    }

    @Test
    fun `the TV activity has a leanback launcher intent and a banner`() {
        val tv = manifest.getElementsByTagName("activity").elements().single { it.attr("name") == ".TvActivity" }
        val categories = tv.getElementsByTagName("category").elements().map { it.attr("name") }

        assertTrue("android.intent.category.LEANBACK_LAUNCHER" in categories)
        assertEquals("@drawable/banner", tv.attr("banner"))
    }

    @Test
    fun `the phone activity keeps the regular launcher and is not offered on TV`() {
        val phone = manifest.getElementsByTagName("activity").elements().single { it.attr("name") == ".MainActivity" }
        val categories = phone.getElementsByTagName("category").elements().map { it.attr("name") }

        assertTrue("android.intent.category.LAUNCHER" in categories)
        assertTrue("android.intent.category.LEANBACK_LAUNCHER" !in categories)
    }

    @Test
    fun `the banner is 320 by 180 dp at every density`() {
        val scales = mapOf("mdpi" to 1, "hdpi" to 1.5, "xhdpi" to 2, "xxhdpi" to 3)
        scales.forEach { (density, scale) ->
            val image = ImageIO.read(File("src/main/res/drawable-$density/banner.png"))
            assertEquals(
                (320 * scale.toDouble()).toInt() to (180 * scale.toDouble()).toInt(),
                image.width to image.height,
                density,
            )
        }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
