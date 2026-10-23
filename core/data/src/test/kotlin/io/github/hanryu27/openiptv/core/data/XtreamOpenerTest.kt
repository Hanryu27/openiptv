package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.network.DefaultXtreamOpener
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Comprueba las peticiones a `player_api.php` y `xmltv.php` sin red: un interceptor las anota y responde. */
class XtreamOpenerTest {
    private val requests = mutableListOf<Request>()
    private var code = 200

    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor(
                Interceptor { chain ->
                    requests += chain.request()
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("test")
                        .body("{}".toResponseBody())
                        .build()
                },
            ).build()

    private fun source(
        server: String,
        userAgent: String? = null,
        referer: String? = null,
    ) = Source(
        id = 1,
        type = SourceType.XTREAM,
        name = "x",
        location = server,
        username = "us er",
        userAgent = userAgent,
        referer = referer,
    )

    @Test
    fun `login and actions go to player_api with encoded credentials`() =
        runTest {
            val opener = DefaultXtreamOpener(client)

            opener.api(source("http://xt.example.com:8080"), "p&w=1").close()
            opener.api(source("http://xt.example.com:8080"), "pw", "get_live_streams").close()

            val login = requests[0].url
            assertEquals("/player_api.php", login.encodedPath)
            assertEquals("us er", login.queryParameter("username"))
            assertEquals("p&w=1", login.queryParameter("password"))
            assertEquals(null, login.queryParameter("action"))
            assertEquals("get_live_streams", requests[1].url.queryParameter("action"))
        }

    @Test
    fun `a trailing slash or a base path in the server is respected`() =
        runTest {
            val opener = DefaultXtreamOpener(client)

            opener.api(source("http://xt.example.com:8080/"), "pw").close()
            opener.api(source("http://xt.example.com/panel/"), "pw").close()
            opener.guide(source("https://xt.example.com"), "pw").close()

            assertEquals("/player_api.php", requests[0].url.encodedPath)
            assertEquals("/panel/player_api.php", requests[1].url.encodedPath)
            assertEquals("/xmltv.php", requests[2].url.encodedPath)
        }

    @Test
    fun `source user agent and referer are sent, with a default user agent`() =
        runTest {
            val opener = DefaultXtreamOpener(client)

            opener.api(source("http://h", userAgent = "Agente/2", referer = "https://r/"), "pw").close()
            opener.api(source("http://h"), "pw").close()

            assertEquals("Agente/2", requests[0].header("User-Agent"))
            assertEquals("https://r/", requests[0].header("Referer"))
            assertEquals("OpenIPTV", requests[1].header("User-Agent"))
            assertEquals(null, requests[1].header("Referer"))
        }

    @Test
    fun `http errors and invalid servers are mapped`() =
        runTest {
            val opener = DefaultXtreamOpener(client)
            code = 403
            val http = assertFailsWith<ImportException> { opener.api(source("http://h"), "pw") }
            assertEquals(ImportError.Http(403), http.error)

            val invalid = assertFailsWith<ImportException> { opener.api(source("not a url"), "pw") }
            assertEquals(ImportError.InvalidUrl, invalid.error)
        }
}
