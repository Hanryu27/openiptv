package io.github.hanryu27.openiptv.core.data.epg

import android.util.Xml
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlEvent
import io.github.hanryu27.openiptv.core.parser.xmltv.XmlReader
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/**
 * [XmlReader] sobre el `XmlPullParser` de Android. `next()` ya une los textos y resuelve las entidades, y el
 * analizador no descarga DTD ni entidades externas.
 */
internal class AndroidXmlReader(
    input: InputStream,
) : XmlReader {
    private val parser: XmlPullParser = Xml.newPullParser().apply { setInput(input, null) }

    override fun next(): XmlEvent {
        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> return XmlEvent.START_TAG
                XmlPullParser.END_TAG -> return XmlEvent.END_TAG
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> return XmlEvent.TEXT
                XmlPullParser.END_DOCUMENT -> return XmlEvent.END_DOCUMENT
            }
        }
    }

    override val name: String get() = parser.name

    override val text: String get() = parser.text.orEmpty()

    override fun attribute(name: String): String? = parser.getAttributeValue(null, name)
}
