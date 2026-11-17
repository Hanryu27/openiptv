package io.github.hanryu27.openiptv.core.ui.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.hanryu27.openiptv.core.model.LocalNetwork

/**
 * Acción que pide el permiso de red local (Android 17+, D54) si alguna de las URLs es de la red local y aún no se
 * tiene, y después ejecuta `then`, con permiso o sin él: sin permiso, la importación falla con un mensaje que lo
 * explica. Si no hace falta pedir nada, ejecuta `then` directamente.
 */
@Composable
fun rememberLocalNetworkPermission(): (urls: List<String>, then: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            pending?.invoke()
            pending = null
        }
    return remember(context, launcher) {
        { urls, then ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
                urls.any(LocalNetwork::isLocalUrl) &&
                !context.hasLocalNetworkPermission()
            ) {
                pending = then
                launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                then()
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
private fun Context.hasLocalNetworkPermission(): Boolean =
    checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
