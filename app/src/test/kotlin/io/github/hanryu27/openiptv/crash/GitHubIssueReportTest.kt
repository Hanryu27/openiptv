package io.github.hanryu27.openiptv.crash

import org.junit.Test
import java.net.URLDecoder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GitHubIssueReportTest {
    private val trace =
        """
        java.lang.IllegalStateException: boom
        	at io.github.hanryu27.openiptv.Foo.bar(Foo.kt:12)
        	at io.github.hanryu27.openiptv.Foo.baz(Foo.kt:34)
        """.trimIndent()

    private val report =
        GitHubIssueReport.Report(
            versionName = "0.1.0",
            versionCode = "1",
            androidVersion = "17",
            brand = "google",
            model = "Pixel 6a",
            date = "2026-11-13T17:36:04.089+01:00",
            stackTrace = trace,
            comment = "Cambiando de canal & con 100% de volumen",
        )

    private fun query(
        url: String,
        name: String,
    ): String {
        val raw =
            url
                .substringAfter("?")
                .split("&")
                .first { it.startsWith("$name=") }
                .substringAfter("=")
        return URLDecoder.decode(raw, Charsets.UTF_8)
    }

    @Test
    fun `the link opens a new issue with the title and the whole report`() {
        val url = GitHubIssueReport.url(report)

        assertTrue(url.startsWith("${GitHubIssueReport.NEW_ISSUE_URL}?title="))
        assertEquals("Crash: IllegalStateException (0.1.0)", query(url, "title"))
        val body = query(url, "body")
        assertTrue("**Version:** 0.1.0 (1)" in body)
        assertTrue("**Device:** google Pixel 6a" in body)
        assertTrue("Cambiando de canal & con 100% de volumen" in body)
        assertTrue("```\n$trace\n```" in body)
    }

    @Test
    fun `spaces are encoded so that GitHub does not show plus signs`() {
        assertFalse('+' in GitHubIssueReport.url(report))
    }

    @Test
    fun `an empty comment leaves out its section`() {
        assertFalse("What I was doing" in GitHubIssueReport.body(report.copy(comment = " ")))
    }

    @Test
    fun `a long trace is cut from the end to fit in a url`() {
        val long = trace + "\n" + (1..2_000).joinToString("\n") { "\tat a.b.C.m$it(C.kt:$it)" }

        val url = GitHubIssueReport.url(report.copy(stackTrace = long))

        assertTrue(url.length <= GitHubIssueReport.MAX_URL_LENGTH)
        val body = query(url, "body")
        assertTrue("java.lang.IllegalStateException: boom" in body)
        assertTrue("… (truncated)" in body)
        assertFalse("C.m2000" in body)
    }

    @Test
    fun `a trace without a class name still gets a title`() {
        assertEquals("Crash: unknown error (0.1.0)", GitHubIssueReport.title(report.copy(stackTrace = "")))
    }
}
