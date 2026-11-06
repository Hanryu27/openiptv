package io.github.hanryu27.openiptv.crash

/**
 * Quita de un informe de fallo lo que podría identificar al usuario o su proveedor (REQ-NF-04). Los mensajes de las
 * excepciones de red de Media3 y OkHttp pueden llevar la URL del stream, y en Xtream esa URL lleva usuario y
 * contraseña. Las clases, los métodos y las líneas de la traza se conservan.
 */
object CrashReportRedactor {
    private val url = Regex("""\b[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"'<>()]+""")
    private val credentialParam = Regex("""(?i)\b(username|password|user|pass|token)=[^&\s"'<>]+""")
    private val xtreamPath = Regex("""/(live|movie|series|timeshift)/[^/\s"'<>]+/[^/\s"'<>]+/""")
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val resolveHost = Regex("""(?i)(resolve host ")[^"]+(")""")
    private val connectTo = Regex("""(?i)(connect to )[^\s/]+""")

    fun redact(text: String): String =
        text
            .replace(url, "<url>")
            .replace(credentialParam) { "${it.groupValues[1]}=<redacted>" }
            .replace(xtreamPath) { "/${it.groupValues[1]}/<user>/<pass>/" }
            .replace(resolveHost, "$1<host>$2")
            .replace(connectTo, "$1<host>")
            .replace(ipv4, "<ip>")
}
