package io.github.hanryu27.openiptv.core.model

import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

/**
 * Direcciones de la red local (D54). Desde Android 17, una app con targetSdk 37 necesita el permiso
 * `ACCESS_LOCAL_NETWORK` para conectarse a ellas; sin él, la conexión no llega a abrirse.
 */
object LocalNetwork {
    private const val BYTE_MASK = 0xFF
    private const val IPV4_BYTES = 4
    private const val IPV4_PRIVATE_A = 10
    private const val IPV4_PRIVATE_B = 172
    private const val IPV4_PRIVATE_B_SECOND_MIN = 16
    private const val IPV4_PRIVATE_B_SECOND_MAX = 31
    private const val IPV4_PRIVATE_C = 192
    private const val IPV4_PRIVATE_C_SECOND = 168
    private const val IPV4_LINK_LOCAL = 169
    private const val IPV4_LINK_LOCAL_SECOND = 254
    private const val IPV6_ULA_MASK = 0xFE
    private const val IPV6_ULA = 0xFC
    private const val IPV6_LINK_LOCAL_FIRST = 0xFE
    private const val IPV6_LINK_LOCAL_SECOND_MASK = 0xC0
    private const val IPV6_LINK_LOCAL_SECOND = 0x80

    /** Sufijos de nombres que solo existen dentro de una red local (mDNS y los habituales en routers). */
    private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".localdomain")

    private val NETWORK_SCHEMES = setOf("http", "https", "rtsp", "rtmp", "rtmps", "udp", "rtp")

    /** IPv4 privada (RFC 1918) o de enlace local, o IPv6 única local (fc00::/7) o de enlace local (fe80::/10). */
    fun isLocalAddress(address: InetAddress): Boolean {
        val bytes = address.address.map { it.toInt() and BYTE_MASK }
        return if (bytes.size == IPV4_BYTES) {
            val (first, second) = bytes
            first == IPV4_PRIVATE_A ||
                (first == IPV4_PRIVATE_B && second in IPV4_PRIVATE_B_SECOND_MIN..IPV4_PRIVATE_B_SECOND_MAX) ||
                (first == IPV4_PRIVATE_C && second == IPV4_PRIVATE_C_SECOND) ||
                (first == IPV4_LINK_LOCAL && second == IPV4_LINK_LOCAL_SECOND)
        } else {
            val (first, second) = bytes
            (first and IPV6_ULA_MASK) == IPV6_ULA ||
                (first == IPV6_LINK_LOCAL_FIRST && (second and IPV6_LINK_LOCAL_SECOND_MASK) == IPV6_LINK_LOCAL_SECOND)
        }
    }

    /**
     * `true` si [host] es una IP de la red local o un nombre que solo existe en ella: sin punto (`nas`) o con un
     * sufijo local (`tvheadend.local`). Un nombre normal que resuelve a una IP local no se detecta aquí; para eso
     * está la comprobación tras resolverlo. `localhost` y las IP de loopback no cuentan: Android no las restringe.
     */
    fun isLocalHost(host: String): Boolean {
        val name =
            host
                .trim()
                .removePrefix("[")
                .removeSuffix("]")
                .lowercase()
                .removeSuffix(".")
        if (name.isEmpty() || name == "localhost") return false
        literalAddress(name)?.let { return isLocalAddress(it) }
        return '.' !in name || LOCAL_SUFFIXES.any { name.endsWith(it) }
    }

    /** `true` si [host] es una IP de la red local escrita tal cual (no un nombre: no se resuelve). */
    fun isLocalIp(host: String): Boolean =
        literalAddress(host.trim().removePrefix("[").removeSuffix("]"))?.let(::isLocalAddress) ?: false

    /** `true` si [url] es una dirección de red (`http`, `rtsp`...) cuyo servidor está en la red local. */
    fun isLocalUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in NETWORK_SCHEMES) return false
        return uri.host?.let(::isLocalHost) ?: false
    }

    /** La IP si [name] es una IP escrita tal cual; `null` si es un nombre (no se resuelve). */
    private fun literalAddress(name: String): InetAddress? {
        val looksLiteral = ':' in name || name.all { it.isDigit() || it == '.' }
        if (!looksLiteral) return null
        return try {
            InetAddress.getByName(name)
        } catch (_: UnknownHostException) {
            null
        }
    }
}

/**
 * La conexión a un servidor de la red local se ha bloqueado porque falta el permiso `ACCESS_LOCAL_NETWORK` (D54).
 * Hereda de [UnknownHostException] para que OkHttp y Media3 la traten como un fallo de conexión.
 */
class LocalNetworkDeniedException : UnknownHostException("Local network access is not allowed")
