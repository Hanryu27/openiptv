package io.github.hanryu27.openiptv.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage

/** Póster o carátula con caché (Coil), en proporción 2:3; sin imagen o si falla, las iniciales del título. */
@Composable
fun Poster(
    imageUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val boxModifier = modifier.aspectRatio(POSTER_RATIO).clip(shape)
    if (imageUrl.isNullOrBlank()) {
        PosterPlaceholder(title, boxModifier)
        return
    }
    SubcomposeAsyncImage(
        model = imageUrl,
        contentDescription = title,
        modifier = boxModifier,
        contentScale = ContentScale.Crop,
        loading = { PosterPlaceholder(title, Modifier) },
        error = { PosterPlaceholder(title, Modifier) },
    )
}

private const val POSTER_RATIO = 2f / 3f

@Composable
private fun PosterPlaceholder(
    title: String,
    modifier: Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialsOf(title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(4.dp),
        )
    }
}
