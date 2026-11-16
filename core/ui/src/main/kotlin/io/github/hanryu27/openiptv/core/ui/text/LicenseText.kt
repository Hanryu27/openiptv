package io.github.hanryu27.openiptv.core.ui.text

import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary

/**
 * Texto de las licencias de [this] para mostrarlo entero: cada licencia con su nombre y su texto o, si no se conoce,
 * dónde leerlo ([fullTextAt] con un `%1$s` para la URL).
 */
fun OpenSourceLibrary.licenseText(fullTextAt: String): String =
    licenses.joinToString("\n\n") { license ->
        val body = license.text ?: license.url?.let { fullTextAt.format(it) }.orEmpty()
        if (licenses.size > 1) "${license.name}\n\n$body" else body
    }

/**
 * Los textos de licencia vienen cortados a unas 80 columnas; en pantalla se leen mejor como párrafos que se ajustan
 * al ancho. Une las líneas de cada párrafo (separados por una línea en blanco) y conserva los párrafos.
 */
fun String.reflowParagraphs(): String =
    split(Regex("""\n\s*\n"""))
        .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() }.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
