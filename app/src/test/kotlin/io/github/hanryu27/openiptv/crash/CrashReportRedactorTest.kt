package io.github.hanryu27.openiptv.crash

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Protege REQ-NF-04 en los informes de fallos: ni URLs, ni credenciales, ni el servidor del usuario. */
class CrashReportRedactorTest {
    private val secrets = listOf("demo-user", "s3cret-pass", "iptv.example.net", "203.0.113.7", "tok123")

    private fun assertClean(text: String) {
        secrets.forEach { assertFalse(it in text, "\"$it\" left in:\n$text") }
    }

    @Test
    fun `a media3 network error loses its stream url but keeps the trace readable`() {
        val trace =
            """
            androidx.media3.exoplayer.ExoPlaybackException: Source error
            	at androidx.media3.exoplayer.ExoPlayerImplInternal.handleIoException(ExoPlayerImplInternal.java:736)
            Caused by: androidx.media3.datasource.HttpDataSource${'$'}InvalidResponseCodeException: Response code: 403 (http://iptv.example.net:8080/live/demo-user/s3cret-pass/1234.m3u8)
            	at androidx.media3.datasource.DefaultHttpDataSource.open(DefaultHttpDataSource.java:410)
            """.trimIndent()

        val clean = CrashReportRedactor.redact(trace)

        assertClean(clean)
        assertTrue("Response code: 403 (<url>)" in clean)
        assertTrue("ExoPlayerImplInternal.java:736" in clean)
        assertTrue("Caused by: androidx.media3.datasource.HttpDataSource" in clean)
    }

    @Test
    fun `urls of every scheme, query credentials and xtream paths are removed`() {
        listOf(
            "rtsp://demo-user:s3cret-pass@iptv.example.net/stream",
            "https://iptv.example.net/get.php?username=demo-user&password=s3cret-pass&type=m3u_plus",
            "content://com.android.providers/document/iptv.example.net",
            "opening /timeshift/demo-user/s3cret-pass/120/2026-11-06:10-00/42.ts",
            "query username=demo-user&password=s3cret-pass&token=tok123",
        ).forEach { assertClean(CrashReportRedactor.redact(it)) }

        assertEquals(
            "opening /movie/<user>/<pass>/7.mkv",
            CrashReportRedactor.redact("opening /movie/demo-user/s3cret-pass/7.mkv"),
        )
    }

    @Test
    fun `dns and connection errors lose the server name and address`() {
        val clean =
            CrashReportRedactor.redact(
                """
                java.net.UnknownHostException: Unable to resolve host "iptv.example.net": No address associated with hostname
                java.net.ConnectException: Failed to connect to iptv.example.net/203.0.113.7:8080
                """.trimIndent(),
            )

        assertClean(clean)
        assertTrue("Unable to resolve host \"<host>\"" in clean)
    }

    @Test
    fun `class names and file lines are not mistaken for hosts`() {
        val frame = "\tat io.github.hanryu27.openiptv.core.playback.PlaybackService.onCreate(PlaybackService.kt:12)"
        assertEquals(frame, CrashReportRedactor.redact(frame))
    }

    @Test
    fun `the redactor is registered for acra`() {
        val services = File("src/main/resources/META-INF/services/org.acra.config.ReportingAdministrator").readText()
        assertEquals(RedactingAdministrator::class.java.name, services.trim())
    }
}
