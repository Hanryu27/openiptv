package io.github.hanryu27.openiptv.feature.tv.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.ui.components.ChannelLogo
import io.github.hanryu27.openiptv.feature.tv.R

/**
 * Fila de canal para TV: el canal (OK reproduce) y, a su derecha, los botones de [actions] y la estrella de favorito.
 * Cada botón es un elemento de foco propio: con la flecha derecha se pasa del canal a sus botones.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvChannelRow(
    channel: Channel,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    showGroup: Boolean = false,
    nowNext: NowNext? = null,
    nowMillis: Long = 0L,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ListItem(
            selected = false,
            onClick = onPlay,
            modifier = Modifier.weight(1f),
            leadingContent = { ChannelLogo(channel.logoUrl, channel.name, size = 48.dp) },
            overlineContent = channel.number?.let { number -> { Text(number.toString()) } },
            headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent =
                if ((showGroup && channel.groupTitle != NO_GROUP) || nowNext != null) {
                    {
                        Column {
                            if (showGroup && channel.groupTitle != NO_GROUP) {
                                Text(
                                    channel.groupTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (nowNext != null) TvNowNext(nowNext, nowMillis)
                        }
                    }
                } else {
                    null
                },
        )
        actions()
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription =
                    stringResource(
                        if (isFavorite) R.string.tv_favorite_remove else R.string.tv_favorite_add,
                    ),
            )
        }
    }
}
