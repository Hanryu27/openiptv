package io.github.hanryu27.openiptv.core.data.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.LocalNetwork
import io.github.hanryu27.openiptv.core.model.LocalNetworkDeniedException
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress

/**
 * Sin el permiso `ACCESS_LOCAL_NETWORK` (Android 17+, D54), las conexiones a la red local no se abren y acaban en un
 * tiempo de espera que parece un servidor caído. Este guardia las corta antes con [LocalNetworkDeniedException], para
 * que la app diga qué pasa: como [Interceptor] para las IP escritas tal cual (OkHttp no las pasa por [Dns]) y como
 * [Dns] para los nombres que resuelven a una IP local.
 */
class LocalNetworkGuard(
    private val context: Context,
    private val dns: Dns = Dns.SYSTEM,
) : Interceptor,
    Dns {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (LocalNetwork.isLocalIp(chain.request().url.host) && denied()) throw LocalNetworkDeniedException()
        return chain.proceed(chain.request())
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = dns.lookup(hostname)
        if (!denied()) return addresses
        // Sin permiso, una IP local no llegaría a conectar: se prueban solo las demás, si las hay.
        return addresses.filterNot(LocalNetwork::isLocalAddress).ifEmpty { throw LocalNetworkDeniedException() }
    }

    private fun denied(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
}

/** El [ImportError] de un fallo de red al importar. */
internal fun IOException.importError(): ImportError =
    if (generateSequence(this as Throwable?) { it.cause }.any { it is LocalNetworkDeniedException }) {
        ImportError.LocalNetworkDenied
    } else {
        ImportError.Unreachable
    }
