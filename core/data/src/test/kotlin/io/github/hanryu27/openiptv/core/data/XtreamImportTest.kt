package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.repo.StreamUrlResolver
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import io.github.hanryu27.openiptv.core.model.XtreamUrls
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class XtreamImportTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private fun resource(name: String) =
        checkNotNull(javaClass.getResourceAsStream("/xtream/$name")) { "falta $name" }.bufferedReader().readText()

    private fun serve(account: String = "account-ok.json") {
        env.xtreamOpener.api[null] = resource(account)
        env.xtreamOpener.api["get_live_categories"] = resource("categories.json")
        env.xtreamOpener.api["get_live_streams"] = resource("live-streams.json")
    }

    private suspend fun addAccount(format: XtreamFormat = XtreamFormat.M3U8): Long =
        env.sources.add(
            SourceDraft(
                type = SourceType.XTREAM,
                name = "Cuenta",
                location = "http://xt.example.com:8080",
                username = "demo",
                password = "s3cret-pass",
                outputFormat = format,
            ),
        )

    @Test
    fun `imports live channels grouped by category in category order`() =
        runTest {
            serve()
            val id = addAccount()

            assertEquals(3, env.sources.refresh(id).getOrThrow())

            val groups = env.channels.observeGroups(id).first()
            assertEquals(listOf("Nacionales", "Deportes", NO_GROUP), groups.map { it.title })
            val all = env.channels.observeAllChannels(id).first()
            assertEquals(listOf("La 1 HD", "Deportes 1", "Radio Ejemplo"), all.map { it.name })

            val first = all.first()
            assertEquals("la1.es", first.tvgId)
            assertEquals(1, first.number)
            assertEquals("https://example.com/la1.png", first.logoUrl)
            assertEquals("xtream", first.catchupType)
            assertEquals(3, first.catchupDays)
        }

    @Test
    fun `stored channels never contain the credentials`() =
        runTest {
            serve()
            val id = addAccount()
            env.sources.refresh(id).getOrThrow()

            val all = env.channels.observeAllChannels(id).first()

            assertEquals(
                listOf("xtream://live/101", "xtream://live/102", "xtream://live/104"),
                all.map { it.streamUrl },
            )
            assertTrue(all.none { it.streamUrl.contains("s3cret-pass") || it.streamUrl.contains("demo") })
        }

    @Test
    fun `saves the account status and expiry`() =
        runTest {
            serve()
            val id = addAccount()
            env.sources.refresh(id).getOrThrow()

            val source = assertNotNull(env.sources.getSource(id))
            val account = assertNotNull(source.account)
            assertEquals("Active", account.status)
            assertEquals(1_798_761_600_000L, account.expiresAt)
            assertEquals(2, account.maxConnections)
            assertEquals(listOf("m3u8", "ts"), account.allowedFormats)
            assertTrue(account.isActive)
            assertNull(source.lastError)
            assertNotNull(source.lastRefreshAt)
        }

    @Test
    fun `wrong credentials fail with an auth error and keep earlier channels`() =
        runTest {
            serve()
            val id = addAccount()
            env.sources.refresh(id).getOrThrow()

            serve(account = "account-auth-failed.json")
            val result = env.sources.refresh(id)

            assertIs<ImportError.AuthFailed>(env.sources.getSource(id)?.lastError)
            assertTrue(result.isFailure)
            assertEquals(
                3,
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .size,
            )
        }

    @Test
    fun `an expired account is reported with its status but its state is still saved`() =
        runTest {
            serve(account = "account-expired.json")
            val id = addAccount()

            env.sources.refresh(id)

            val source = assertNotNull(env.sources.getSource(id))
            assertEquals(ImportError.AccountInactive("Expired"), source.lastError)
            assertEquals("Expired", source.account?.status)
            assertFalse(source.account?.isActive ?: true)
        }

    @Test
    fun `a server that is not Xtream is reported`() =
        runTest {
            serve()
            env.xtreamOpener.api[null] = "<html>Welcome to nginx</html>"
            val id = addAccount()

            env.sources.refresh(id)

            assertEquals(ImportError.NotXtream, env.sources.getSource(id)?.lastError)
        }

    @Test
    fun `an account without channels is reported as empty`() =
        runTest {
            serve()
            env.xtreamOpener.api["get_live_streams"] = "[]"
            val id = addAccount()

            env.sources.refresh(id)

            assertEquals(ImportError.Empty, env.sources.getSource(id)?.lastError)
        }

    @Test
    fun `unreachable servers and rejected requests are reported`() =
        runTest {
            val id = addAccount()
            env.xtreamOpener.failure = ImportError.Unreachable
            env.sources.refresh(id)
            assertEquals(ImportError.Unreachable, env.sources.getSource(id)?.lastError)

            env.xtreamOpener.failure = ImportError.Http(403)
            env.sources.refresh(id)
            assertEquals(ImportError.Http(403), env.sources.getSource(id)?.lastError)
        }

    @Test
    fun `a lost password fails as an auth error without calling the server`() =
        runTest {
            serve()
            val id = addAccount()
            env.secrets.remove(assertNotNull(env.sources.getSource(id)?.credentialRef))

            env.sources.refresh(id)

            assertEquals(ImportError.AuthFailed, env.sources.getSource(id)?.lastError)
            assertTrue(env.xtreamOpener.requests.isEmpty())
            assertFalse(env.sources.hasPassword(assertNotNull(env.sources.getSource(id))))
        }

    @Test
    fun `hidden groups survive a refresh`() =
        runTest {
            serve()
            val id = addAccount()
            env.sources.refresh(id).getOrThrow()
            env.channels.setGroupHidden(id, "Deportes", true)

            env.sources.refresh(id).getOrThrow()

            val deportes =
                env.channels
                    .observeGroups(id)
                    .first()
                    .first { it.title == "Deportes" }
            assertTrue(deportes.hidden)
        }

    @Test
    fun `the resolver builds the real URL with the chosen format only when asked`() =
        runTest {
            serve()
            val id = addAccount(XtreamFormat.TS)
            env.sources.refresh(id).getOrThrow()
            val source = assertNotNull(env.sources.getSource(id))
            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .first()
            val resolver = StreamUrlResolver(env.secrets)

            assertEquals(
                "http://xt.example.com:8080/live/demo/s3cret-pass/101.ts",
                resolver.resolve(channel, source),
            )
        }

    @Test
    fun `the resolver falls back to an allowed format and to the stored URL for M3U`() =
        runTest {
            serve()
            // La cuenta del ejemplo permite m3u8 y ts; si solo permitiera ts, un m3u8 preferido pasaría a ts.
            assertEquals(XtreamFormat.TS, XtreamFormat.choose(XtreamFormat.M3U8, listOf("ts")))
            assertEquals(XtreamFormat.M3U8, XtreamFormat.choose(XtreamFormat.M3U8, emptyList()))
            assertEquals(XtreamFormat.TS, XtreamFormat.choose(XtreamFormat.TS, listOf("m3u8", "ts")))

            val m3uId = env.addUrlSource()
            env.opener.reply = Reply.Content(playlist(Triple("Uno", "http://h/1", "G")))
            env.sources.refresh(m3uId).getOrThrow()
            val channel =
                env.channels
                    .observeAllChannels(m3uId)
                    .first()
                    .single()
            val resolver = StreamUrlResolver(env.secrets)
            assertEquals("http://h/1", resolver.resolve(channel, env.sources.getSource(m3uId)))
        }

    @Test
    fun `the resolver gives null for an Xtream channel whose password is gone`() =
        runTest {
            serve()
            val id = addAccount()
            env.sources.refresh(id).getOrThrow()
            val source = assertNotNull(env.sources.getSource(id))
            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .first()
            env.secrets.remove(assertNotNull(source.credentialRef))

            assertNull(StreamUrlResolver(env.secrets).resolve(channel, source))
        }

    @Test
    fun `URLs encode special characters in the credentials`() {
        assertEquals(
            "http://h:80/live/a%40b/p%2Fw%20x/7.m3u8",
            XtreamUrls.live("http://h:80/", "a@b", "p/w x", 7, XtreamFormat.M3U8),
        )
        assertEquals(7L, XtreamUrls.streamIdOf(XtreamUrls.stub(7)))
        assertNull(XtreamUrls.streamIdOf("http://h/1"))
    }
}
