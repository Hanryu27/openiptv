package io.github.hanryu27.openiptv.core.parser

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * `:core:parser` y `:core:model` son módulos JVM que corren dentro de la app (minSdk 26) y compilan contra un JDK 17,
 * así que el compilador no avisa si usan una función de Java que el teléfono no tiene. Ya pasó con
 * `InputStream.readNBytes` (Android 13): funcionaba en el emulador y se caía en un Pixel con Android 11.
 *
 * Esta prueba busca en su código las funciones de Java 9 o posterior más probables.
 */
class AndroidApiGuardTest {
    private val forbidden =
        listOf(
            "readNBytes(",
            "readAllBytes(",
            "transferTo(",
            "List.of(",
            "Set.of(",
            "Map.of(",
            "Map.entry(",
            ".strip()",
            ".stripLeading()",
            ".stripTrailing()",
            "Objects.requireNonNullElse(",
        )

    /** Funciones que existen en Android, pero solo con la sobrecarga de Java 10 se rompen en versiones antiguas. */
    private val forbiddenPatterns =
        listOf(
            Regex("""URLEncoder\.encode\([^)]*Charset"""),
            Regex("""URLDecoder\.decode\([^)]*Charset"""),
        )

    @Test
    fun `main sources avoid Java APIs newer than Android 8 has`() {
        val roots = listOf(File("src/main"), File("../model/src/main"))
        val offenders =
            roots
                .filter { it.exists() }
                .flatMap { root ->
                    root.walkTopDown().filter { it.extension == "kt" || it.extension == "java" }.toList()
                }.flatMap { file ->
                    file.readLines().mapIndexedNotNull { index, line ->
                        val code = line.substringBefore("//")
                        val text = forbidden.firstOrNull { it in code }
                        val pattern = forbiddenPatterns.firstOrNull { it.containsMatchIn(code) }?.pattern
                        (text ?: pattern)?.let { "${file.path}:${index + 1} usa $it" }
                    }
                }

        assertTrue(offenders.isEmpty(), "APIs de Java no disponibles en Android 8:\n" + offenders.joinToString("\n"))
    }
}
