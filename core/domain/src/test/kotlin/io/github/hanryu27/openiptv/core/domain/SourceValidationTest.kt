package io.github.hanryu27.openiptv.core.domain

import io.github.hanryu27.openiptv.core.domain.usecase.SourceValidation
import io.github.hanryu27.openiptv.core.model.SourceFieldError
import io.github.hanryu27.openiptv.core.model.SourceType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceValidationTest {
    @Test
    fun `an empty form reports a name and a url error`() {
        val errors = SourceValidation.validate(SourceType.M3U_URL, "  ", "")

        assertEquals(SourceFieldError.NAME_REQUIRED, errors[SourceValidation.Field.NAME])
        assertEquals(SourceFieldError.URL_REQUIRED, errors[SourceValidation.Field.LOCATION])
    }

    @Test
    fun `only http and https urls with a host are accepted`() {
        fun error(url: String) =
            SourceValidation.validate(SourceType.M3U_URL, "x", url)[SourceValidation.Field.LOCATION]

        assertNull(error("http://example.com/list.m3u"))
        assertNull(error(" https://example.com:8080/get.php?username=u&password=p "))
        assertEquals(SourceFieldError.URL_INVALID, error("ftp://example.com/list.m3u"))
        assertEquals(SourceFieldError.URL_INVALID, error("example.com/list.m3u"))
        assertEquals(SourceFieldError.URL_INVALID, error("http://"))
        assertEquals(SourceFieldError.URL_INVALID, error("http://exa mple.com"))
    }

    @Test
    fun `a file source needs a chosen file`() {
        assertEquals(
            SourceFieldError.FILE_REQUIRED,
            SourceValidation.validate(SourceType.M3U_FILE, "x", "")[SourceValidation.Field.LOCATION],
        )
        assertTrue(SourceValidation.validate(SourceType.M3U_FILE, "x", "content://doc/1").isEmpty())
    }

    @Test
    fun `an Xtream account needs server, user and password`() {
        val errors = SourceValidation.validate(SourceType.XTREAM, "Cuenta", "example.com", "", "")

        assertEquals(SourceFieldError.URL_INVALID, errors[SourceValidation.Field.LOCATION])
        assertEquals(SourceFieldError.USERNAME_REQUIRED, errors[SourceValidation.Field.USERNAME])
        assertEquals(SourceFieldError.PASSWORD_REQUIRED, errors[SourceValidation.Field.PASSWORD])
        assertTrue(SourceValidation.validate(SourceType.XTREAM, "Cuenta", "http://h:8080", "u", "p").isEmpty())
    }

    @Test
    fun `editing an Xtream account may leave the password empty`() {
        val errors =
            SourceValidation.validate(SourceType.XTREAM, "Cuenta", "http://h:8080", "u", "", passwordRequired = false)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `guide urls are optional but must be valid, one or several`() {
        fun error(epg: String) =
            SourceValidation.validate(
                SourceType.M3U_URL,
                "x",
                "http://h/l.m3u",
                epgUrl = epg,
            )[SourceValidation.Field.EPG_URL]

        assertNull(error(""))
        assertNull(error("https://e.example/epg.xml.gz"))
        assertNull(error("https://e.example/a.xml, http://e.example/b.xml.gz"))
        assertEquals(SourceFieldError.URL_INVALID, error("https://e.example/a.xml, nonsense"))
    }
}
