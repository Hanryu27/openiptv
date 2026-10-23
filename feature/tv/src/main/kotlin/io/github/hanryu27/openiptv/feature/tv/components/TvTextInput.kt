package io.github.hanryu27.openiptv.feature.tv.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.feature.tv.R

private const val MAX_MASK = 12

/**
 * Campo de texto para mando: una fila con la etiqueta y el valor actual. Al pulsar OK abre [TvTextInputDialog],
 * donde está el único campo editable y el teclado en pantalla. Así el foco del D-pad nunca queda atrapado en un
 * campo de texto ni el teclado aparece al pasar por encima.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    secret: Boolean = false,
    hint: String? = null,
) {
    var editing by remember { mutableStateOf(false) }
    ListItem(
        selected = false,
        onClick = { editing = true },
        modifier = modifier.fillMaxWidth(),
        headlineContent = { Text(label) },
        supportingContent = {
            Column {
                Text(
                    if (secret &&
                        value.isNotEmpty()
                    ) {
                        "\u2022".repeat(value.length.coerceAtMost(MAX_MASK))
                    } else {
                        value.ifEmpty { "—" }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (hint != null && error == null) Text(hint, style = MaterialTheme.typography.bodySmall)
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        trailingContent = { Icon(Icons.Filled.Edit, contentDescription = null) },
    )
    if (editing) {
        TvTextInputDialog(
            title = label,
            initial = value,
            keyboardType = keyboardType,
            secret = secret,
            onConfirm = {
                onValueChange(it)
                editing = false
            },
            onDismiss = { editing = false },
        )
    }
}

/** Diálogo con un solo campo de texto: el teclado se abre solo y «Hecho» (o el botón Aceptar) confirma. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTextInputDialog(
    title: String,
    initial: String,
    keyboardType: KeyboardType,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    secret: Boolean = false,
) {
    var text by remember { mutableStateOf(initial) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { fieldFocus.requestFocus() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.width(720.dp).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(text.trim()) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus).moveFocusWithUpDown(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onConfirm(text.trim()) }) { Text(stringResource(R.string.tv_accept)) }
                    Button(onClick = onDismiss) { Text(stringResource(R.string.tv_cancel)) }
                }
            }
        }
    }
}
