package io.github.hanryu27.openiptv.core.data

import io.github.hanryu27.openiptv.core.data.repo.DefaultRecentsRepository
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.NO_GROUP
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class ImportAndRepositoryTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    private suspend fun importList(content: String): Pair<Long, Result<Int>> {
        val id = env.addUrlSource()
        env.opener.reply = Reply.Content(content)
        return id to env.sources.refresh(id)
    }

    private val sample =
        playlist(
            Triple("La 1", "http://h/1", "Nacionales"),
            Triple("Canal Plus", "http://h/2", "Nacionales"),
            Triple("Televisión Española", "http://h/3", "Info"),
            Triple("Sin grupo", "http://h/4", null),
        )

    @Test
    fun `imports channels and groups in list order`() =
        runTest {
            val (id, result) = importList(sample)

            assertEquals(4, result.getOrThrow())
            val groups = env.channels.observeGroups(id).first()
            assertEquals(listOf("Nacionales", "Info", NO_GROUP), groups.map { it.title })
            assertEquals(listOf(2, 1, 1), groups.map { it.channelCount })
            val nacionales = env.channels.observeChannels(id, "Nacionales").first()
            assertEquals(listOf("La 1", "Canal Plus"), nacionales.map { it.name })
            val source = assertNotNull(env.sources.getSource(id))
            assertNotNull(source.lastRefreshAt)
            assertNull(source.lastError)
        }

    @Test
    fun `refresh replaces channels but keeps favorites and hidden groups`() =
        runTest {
            val (id, _) = importList(sample)
            val favourite =
                env.channels
                    .observeChannels(id, "Nacionales")
                    .first()
                    .first()
            env.favorites.toggle(favourite)
            env.channels.setGroupHidden(id, "Info", true)

            env.opener.reply =
                Reply.Content(
                    playlist(
                        Triple("Intruso", "http://h/9", "Nacionales"),
                        Triple("La 1", "http://h/1", "Nacionales"),
                        Triple("Televisión Española", "http://h/3", "Info"),
                    ),
                )
            env.sources.refresh(id).getOrThrow()

            val favs = env.favorites.observe().first()
            assertEquals(listOf("La 1"), favs.map { it.name })
            assertTrue(
                env.channels
                    .observeGroups(id)
                    .first()
                    .first { it.title == "Info" }
                    .hidden,
            )
        }

    @Test
    fun `failed refresh keeps previous channels and records the error`() =
        runTest {
            val (id, _) = importList(sample)

            env.opener.reply = Reply.Failure(ImportError.Http(503))
            val result = env.sources.refresh(id)

            assertEquals(ImportError.Http(503), (result.exceptionOrNull() as ImportException).error)
            assertEquals(
                4,
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .size,
            )
            assertEquals(ImportError.Http(503), env.sources.getSource(id)?.lastError)
        }

    @Test
    fun `empty and non playlist contents are reported clearly`() =
        runTest {
            val (id, empty) = importList("")
            assertEquals(ImportError.Empty, (empty.exceptionOrNull() as ImportException).error)

            env.opener.reply = Reply.Content("<html><body>Login required</body></html>")
            val html = env.sources.refresh(id)
            assertEquals(ImportError.NotPlaylist, (html.exceptionOrNull() as ImportException).error)

            env.opener.reply = Reply.Content("#EXTM3U\n")
            val headerOnly = env.sources.refresh(id)
            assertEquals(ImportError.Empty, (headerOnly.exceptionOrNull() as ImportException).error)
        }

    @Test
    fun `deleting a source removes channels groups favorites and recents`() =
        runTest {
            val (id, _) = importList(sample)
            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .first()
            env.favorites.toggle(channel)
            env.recents.record(channel)
            env.scheduler.schedule(id, RefreshInterval.HOURS_6)

            env.sources.delete(id)

            assertTrue(
                env.channels
                    .observeAllChannels(null)
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.channels
                    .observeGroups(null)
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.favorites
                    .observe()
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.favorites
                    .observeRefs()
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.recents
                    .observe()
                    .first()
                    .isEmpty(),
            )
            assertFalse(env.scheduler.scheduled.containsKey(id))
            assertNull(env.sources.getSource(id))
        }

    @Test
    fun `supports several sources and filtering by source`() =
        runTest {
            val (first, _) = importList(sample)
            val second = env.addUrlSource("Second")
            env.opener.reply = Reply.Content(playlist(Triple("Otro", "http://x/1", "Nacionales")))
            env.sources.refresh(second).getOrThrow()

            assertEquals(
                5,
                env.channels
                    .observeAllChannels(null)
                    .first()
                    .size,
            )
            assertEquals(
                1,
                env.channels
                    .observeAllChannels(second)
                    .first()
                    .size,
            )
            assertEquals(
                4,
                env.channels
                    .observeAllChannels(first)
                    .first()
                    .size,
            )
            // Same-titled groups of different sources are merged in the "all sources" view.
            val merged =
                env.channels
                    .observeGroups(null)
                    .first()
                    .first { it.title == "Nacionales" }
            assertEquals(3, merged.channelCount)
        }

    @Test
    fun `hidden groups are left out of lists and search`() =
        runTest {
            val (id, _) = importList(sample)
            env.channels.setGroupHidden(id, "Info", true)

            assertEquals(
                3,
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .size,
            )
            assertTrue(
                env.channels
                    .search("television", id)
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `search ignores case and accents and matches word prefixes`() =
        runTest {
            val (id, _) = importList(sample)

            assertEquals(
                listOf("Televisión Española"),
                env.channels
                    .search("TELEVISION", id)
                    .first()
                    .map { it.name },
            )
            assertEquals(
                listOf("Televisión Española"),
                env.channels
                    .search("tele espa", id)
                    .first()
                    .map { it.name },
            )
            assertEquals(
                listOf("Canal Plus"),
                env.channels
                    .search("canal", null)
                    .first()
                    .map { it.name },
            )
            assertTrue(
                env.channels
                    .search("   ", id)
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                env.channels
                    .search("\"*-", id)
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `search over 20000 channels is fast`() =
        runTest {
            val content =
                buildString {
                    append("#EXTM3U\n")
                    repeat(
                        20_000,
                    ) { append("#EXTINF:-1 group-title=\"G${it % 40}\",Canal número $it HD\nhttp://h/$it\n") }
                }
            importList(content)

            val start = System.nanoTime()
            val results = env.channels.search("canal numero 12345", null).first()
            val elapsedMs = (System.nanoTime() - start) / 1_000_000

            assertEquals(1, results.size)
            assertTrue(elapsedMs < 300, "search took $elapsedMs ms")
        }

    @Test
    fun `favorites toggle and reorder`() =
        runTest {
            val (id, _) = importList(sample)
            val all = env.channels.observeAllChannels(id).first()
            all.take(3).forEach { env.favorites.toggle(it) }
            assertEquals(
                setOf(
                    all[0].stableKey,
                    all[1].stableKey,
                    all[2].stableKey,
                ),
                env.favorites
                    .observeRefs()
                    .first()
                    .map {
                        it.stableKey
                    }.toSet(),
            )

            env.favorites.reorder(listOf(all[2], all[0], all[1]))
            assertEquals(
                listOf(all[2].name, all[0].name, all[1].name),
                env.favorites
                    .observe()
                    .first()
                    .map { it.name },
            )

            env.favorites.toggle(all[0])
            assertEquals(
                listOf(all[2].name, all[1].name),
                env.favorites
                    .observe()
                    .first()
                    .map { it.name },
            )
        }

    @Test
    fun `quality variants sharing a tvg-id have their own favorite and keep it across refreshes`() =
        runTest {
            val list =
                "#EXTM3U\n" +
                    "#EXTINF:-1 tvg-id=\"eurosport1.es\" group-title=\"D\",Eurosport 1 FHD\nhttp://h/fhd\n" +
                    "#EXTINF:-1 tvg-id=\"eurosport1.es\" group-title=\"D\",Eurosport 1 HD\nhttp://h/hd\n" +
                    "#EXTINF:-1 tvg-id=\"eurosport1.es\" group-title=\"D\",Eurosport 1 SD\nhttp://h/sd\n"
            val (id, _) = importList(list)
            val hd =
                env.channels.observeChannels(id, "D").first().first {
                    it.name.endsWith("HD") &&
                        !it.name.endsWith("FHD")
                }

            env.favorites.toggle(hd)
            assertEquals(
                listOf("Eurosport 1 HD"),
                env.favorites
                    .observe()
                    .first()
                    .map { it.name },
            )

            // The URL changes on refresh (tokens), the tvg-id and the name do not.
            env.opener.reply = Reply.Content(list.replace("http://h/", "http://other/"))
            env.sources.refresh(id).getOrThrow()
            val after = env.favorites.observe().first()
            assertEquals(listOf("Eurosport 1 HD"), after.map { it.name })
            assertEquals("http://other/hd", after.single().streamUrl)
        }

    @Test
    fun `refreshPending imports only the sources that never succeeded`() =
        runTest {
            val fresh = env.addUrlSource("Fresh")
            val done = env.addUrlSource("Done")
            env.opener.reply = Reply.Content(playlist(Triple("Canal", "http://h/1", "G")))
            env.sources.refresh(done).getOrThrow()
            env.opener.reply =
                Reply.Content(playlist(Triple("Nuevo", "http://h/2", "G"), Triple("Otro", "http://h/3", "G")))

            env.sources.refreshPending()

            assertEquals(
                2,
                env.channels
                    .observeAllChannels(fresh)
                    .first()
                    .size,
            )
            assertEquals(
                listOf("Canal"),
                env.channels
                    .observeAllChannels(done)
                    .first()
                    .map { it.name },
            )
        }

    @Test
    fun `recents keep the 20 latest in reverse order`() =
        runTest {
            val content =
                buildString {
                    append("#EXTM3U\n")
                    repeat(30) { append("#EXTINF:-1,Canal $it\nhttp://h/$it\n") }
                }
            val (id, _) = importList(content)
            val all = env.channels.observeAllChannels(id).first()
            all.forEachIndexed { index, channel -> env.recents.record(channel, playedAt = index.toLong()) }
            env.recents.record(all[25], playedAt = 100)

            val recents = env.recents.observe().first()
            assertEquals(DefaultRecentsRepository.MAX_RECENTS, recents.size)
            assertEquals("Canal 25", recents.first().name)
            assertEquals(1, recents.count { it.name == "Canal 25" })
        }

    @Test
    fun `getChannels keeps the requested order and skips unknown ids`() =
        runTest {
            val (id, _) = importList(sample)
            val all = env.channels.observeAllChannels(id).first()

            val result = env.channels.getChannels(listOf(all[2].id, 9_999, all[0].id))

            assertEquals(listOf(all[2].id, all[0].id), result.map { it.id })
        }

    @Test
    fun `an hls playlist url becomes a single channel`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply = Reply.Content("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow.m3u8\n")

            env.sources.refresh(id).getOrThrow()

            val channels = env.channels.observeAllChannels(id).first()
            assertEquals(listOf("https://example.com/list.m3u"), channels.map { it.streamUrl })
        }

    @Test
    fun `per channel headers are stored and restored`() =
        runTest {
            val id = env.addUrlSource()
            env.opener.reply =
                Reply.Content(
                    "#EXTM3U\n#EXTINF:-1,Con cabeceras\n#EXTVLCOPT:http-user-agent=Agente/1\n" +
                        "#EXTVLCOPT:http-referrer=https://r.example/\nhttp://h/1\n",
                )

            env.sources.refresh(id).getOrThrow()

            val channel =
                env.channels
                    .observeAllChannels(id)
                    .first()
                    .single()
            assertEquals(mapOf("User-Agent" to "Agente/1", "Referer" to "https://r.example/"), channel.headers)
        }
}
