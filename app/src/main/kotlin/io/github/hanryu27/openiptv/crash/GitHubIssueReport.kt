package io.github.hanryu27.openiptv.crash

import io.github.hanryu27.openiptv.about.DefaultAboutRepository
import java.net.URLEncoder

/**
 * Convierte un informe de fallo en el enlace de una incidencia nueva de GitHub con el título y el cuerpo ya escritos
 * (D46). El usuario lo revisa en el navegador antes de publicarlo. GitHub no acepta URLs muy largas, así que una traza
 * larga se recorta por el final.
 */
object GitHubIssueReport {
    const val NEW_ISSUE_URL = "${DefaultAboutRepository.SOURCE_CODE_URL}/issues/new"

    /** Por debajo del límite práctico de GitHub (unos 8 KB por URL). */
    const val MAX_URL_LENGTH = 7_500

    private const val MAX_LINE_LENGTH = 300
    private const val TRUNCATED = "… (truncated)"

    data class Report(
        val versionName: String,
        val versionCode: String,
        val androidVersion: String,
        val brand: String,
        val model: String,
        val date: String,
        val stackTrace: String,
        val comment: String,
    )

    fun url(report: Report): String {
        var lines =
            report.stackTrace
                .trimEnd()
                .lines()
                .map { it.take(MAX_LINE_LENGTH) }
        var truncated = false
        while (true) {
            val url = build(report, lines, truncated)
            if (url.length <= MAX_URL_LENGTH || lines.size <= 1) return url
            lines = lines.dropLast(maxOf(1, lines.size / DROP_FRACTION))
            truncated = true
        }
    }

    /** `Crash: <excepción> (<versión>)`, con solo el nombre de la clase: el mensaje puede ser largo. */
    fun title(report: Report): String {
        val exception =
            report.stackTrace
                .lineSequence()
                .firstOrNull()
                ?.substringBefore(':')
                ?.trim()
                ?.substringAfterLast('.')
                .orEmpty()
                .ifEmpty { "unknown error" }
        return "Crash: $exception (${report.versionName})"
    }

    fun body(
        report: Report,
        traceLines: List<String> = report.stackTrace.trimEnd().lines(),
        truncated: Boolean = false,
    ): String =
        buildString {
            appendLine("**Version:** ${report.versionName} (${report.versionCode})")
            appendLine("**Android:** ${report.androidVersion}")
            appendLine("**Device:** ${report.brand} ${report.model}")
            appendLine("**Date:** ${report.date}")
            if (report.comment.isNotBlank()) {
                appendLine()
                appendLine("**What I was doing:**")
                appendLine(report.comment.trim())
            }
            appendLine()
            appendLine("```")
            traceLines.forEach(::appendLine)
            if (truncated) appendLine(TRUNCATED)
            append("```")
        }

    private fun build(
        report: Report,
        traceLines: List<String>,
        truncated: Boolean,
    ): String = "$NEW_ISSUE_URL?title=${encode(title(report))}&body=${encode(body(report, traceLines, truncated))}"

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private const val DROP_FRACTION = 10
}
