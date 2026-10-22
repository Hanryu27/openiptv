package io.github.hanryu27.openiptv.core.data.network

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Impide que una petición https acabe en http por una redirección: las credenciales que lleva la URL (usuario y
 * contraseña de listas y streams) viajarían sin cifrar. Las redirecciones http → https siguen permitidas.
 *
 * Se instala como interceptor de red, de modo que ve cada salto de la redirección.
 */
class HttpsDowngradeGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val request = response.request
        if (response.isRedirect && isDowngrade(request.url, response.header("Location"))) {
            response.close()
            throw IOException("Blocked redirect from https to http")
        }
        return response
    }

    internal companion object {
        /** `true` si [location], resuelta contra [from], deja de usar https. */
        fun isDowngrade(
            from: HttpUrl,
            location: String?,
        ): Boolean {
            if (!from.isHttps || location == null) return false
            val target = from.resolve(location) ?: return false
            return !target.isHttps
        }
    }
}
