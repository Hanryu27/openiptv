package io.github.hanryu27.openiptv.core.parser.xmltv

import java.io.InputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader

/** [XmlReader] de pruebas sobre StAX (no existe en Android). Sin DTD ni entidades externas. */
class StaxXmlReader(
    input: InputStream,
) : XmlReader {
    private val stax: XMLStreamReader =
        XMLInputFactory
            .newFactory()
            .apply {
                setProperty(XMLInputFactory.SUPPORT_DTD, false)
                setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
                setProperty(XMLInputFactory.IS_COALESCING, true)
            }.createXMLStreamReader(input)

    override fun next(): XmlEvent {
        var result: XmlEvent? = null
        while (result == null) {
            result =
                if (!stax.hasNext()) {
                    XmlEvent.END_DOCUMENT
                } else {
                    when (stax.next()) {
                        XMLStreamConstants.START_ELEMENT -> XmlEvent.START_TAG
                        XMLStreamConstants.END_ELEMENT -> XmlEvent.END_TAG
                        XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> XmlEvent.TEXT
                        XMLStreamConstants.END_DOCUMENT -> XmlEvent.END_DOCUMENT
                        else -> null
                    }
                }
        }
        return result
    }

    override val name: String get() = stax.localName

    override val text: String get() = stax.text

    override fun attribute(name: String): String? = stax.getAttributeValue(null, name)
}
