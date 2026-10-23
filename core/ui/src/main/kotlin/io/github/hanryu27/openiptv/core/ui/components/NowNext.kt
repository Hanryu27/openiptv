package io.github.hanryu27.openiptv.core.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.ui.R
import kotlinx.coroutines.delay
import java.util.Date

private const val MINUTE_MS = 60_000L

/** La hora actual, que se actualiza al empezar cada minuto: lo que necesitan las barras de progreso de la guía. */
@Composable
fun rememberMinuteClock(): State<Long> {
    val clock = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - System.currentTimeMillis() % MINUTE_MS)
            clock.longValue = System.currentTimeMillis()
        }
    }
    return clock
}

/** «20:35» o «8:35 PM» según el formato de hora del dispositivo. */
@Composable
fun formatClock(millis: Long): String {
    val context = LocalContext.current
    return remember(millis, context) { DateFormat.getTimeFormat(context).format(Date(millis)) }
}

/**
 * Programa actual con su barra de progreso y, debajo, el siguiente (REQ-EPG-05). Si no se emite nada ahora, solo
 * aparece el siguiente.
 */
@Composable
fun NowNextSummary(
    nowNext: NowNext,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        val current = nowNext.now
        if (current != null) {
            Text(
                current.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
            LinearProgressIndicator(
                progress = { current.progress(nowMillis) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(3.dp),
            )
        }
        nowNext.next?.let { next ->
            Text(
                stringResource(R.string.epg_next, formatClock(next.startMillis), next.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** «1:23:45» o «23:45» para una posición o una duración en milisegundos. */
fun formatDuration(millis: Long): String {
    val total = (millis / SECOND_MS).coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private const val SECOND_MS = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
