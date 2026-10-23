package io.github.hanryu27.openiptv.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.ui.R

@Composable
fun groupDisplayName(title: String): String = title.ifEmpty { stringResource(R.string.group_none) }

/** Fila de canal: logo, número, nombre, grupo y estrella de favorito. [trailing] va antes de la estrella. */
@Composable
fun ChannelRow(
    channel: Channel,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    showGroup: Boolean = false,
    nowNext: NowNext? = null,
    nowMillis: Long = 0L,
    trailing: @Composable () -> Unit = {},
) {
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        leadingContent = { ChannelLogo(channel.logoUrl, channel.name) },
        overlineContent =
            channel.number?.let { number ->
                {
                    Text(
                        stringResource(R.string.channel_number_format, number),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            },
        headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent =
            if ((showGroup && channel.groupTitle != NO_GROUP) || nowNext != null) {
                {
                    Column {
                        if (showGroup && channel.groupTitle != NO_GROUP) {
                            Text(channel.groupTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (nowNext != null) NowNextSummary(nowNext, nowMillis)
                    }
                }
            } else {
                null
            },
        // El contenido final de ListItem se apila, no se alinea: hace falta una fila propia.
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing()
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription =
                            stringResource(
                                if (isFavorite) R.string.favorite_remove else R.string.favorite_add,
                            ),
                        tint =
                            if (isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        },
    )
}
