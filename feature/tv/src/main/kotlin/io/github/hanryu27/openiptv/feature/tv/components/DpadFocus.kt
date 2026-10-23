package io.github.hanryu27.openiptv.feature.tv.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Un campo de texto se queda con el foco aunque el teclado en pantalla esté oculto: el D-pad no sale de él. Con
 * esto, arriba y abajo mueven el foco al campo anterior o siguiente (con el teclado abierto, las teclas las
 * recibe el teclado y no llegan aquí).
 */
fun Modifier.moveFocusWithUpDown(): Modifier =
    composed {
        val focusManager = LocalFocusManager.current
        onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                else -> false
            }
        }
    }
