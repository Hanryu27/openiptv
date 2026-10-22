package io.github.hanryu27.openiptv.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage

/** Logo del canal con caché (Coil); si no hay logo o falla la carga, muestra sus iniciales (REQ-CH-02). */
@Composable
fun ChannelLogo(
    logoUrl: String?,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val shape = RoundedCornerShape(8.dp)
    val boxModifier = modifier.size(size).clip(shape)
    if (logoUrl.isNullOrBlank()) {
        Initials(name, boxModifier)
        return
    }
    // Muchos logos son oscuros o transparentes: sobre un tema oscuro no se verían sin un fondo claro.
    SubcomposeAsyncImage(
        model = logoUrl,
        contentDescription = null,
        modifier = boxModifier.background(LOGO_BACKGROUND).padding(LOGO_PADDING),
        contentScale = ContentScale.Fit,
        loading = { Initials(name, Modifier.size(size)) },
        error = { Initials(name, Modifier.size(size)) },
    )
}

private val LOGO_BACKGROUND = Color(0xFFF1F1F1)
private val LOGO_PADDING = 3.dp

@Composable
private fun Initials(
    name: String,
    modifier: Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialsOf(name),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** Hasta dos iniciales de las primeras palabras del nombre. */
fun initialsOf(name: String): String =
    name
        .split(' ', '-', '_', '.')
        .filter { word -> word.any { it.isLetterOrDigit() } }
        .take(2)
        .joinToString("") { word -> word.first { it.isLetterOrDigit() }.uppercase() }
        .ifEmpty { "?" }
