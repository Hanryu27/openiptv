package io.github.hanryu27.openiptv.feature.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.ui.components.formatClock
import io.github.hanryu27.openiptv.core.ui.R as UiR

/** Barra de progreso: `tv-material` no trae ninguna. */
@Composable
fun TvProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(trackColor),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(color))
    }
}

/** Programa actual con barra de progreso y, debajo, el siguiente (REQ-EPG-05). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvNowNext(
    nowNext: NowNext,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        nowNext.now?.let { current ->
            Text(
                current.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            TvProgressBar(current.progress(nowMillis), Modifier.padding(vertical = 4.dp))
        }
        nowNext.next?.let { next ->
            Text(
                stringResource(UiR.string.epg_next, formatClock(next.startMillis), next.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
