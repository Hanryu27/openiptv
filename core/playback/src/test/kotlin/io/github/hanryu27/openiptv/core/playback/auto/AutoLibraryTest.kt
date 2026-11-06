package io.github.hanryu27.openiptv.core.playback.auto

import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Árbol de navegación de Android Auto (REQ-AUTO-02). */
@RunWith(RobolectricTestRunner::class)
class AutoLibraryTest {
    private val labels = AutoLibrary.Labels("OpenIPTV", "Favoritos", "Recientes", "Grupos")

    private fun channel(
        id: Long,
        group: String = "G",
    ) = Channel(
        id = id,
        sourceId = 1,
        streamUrl = "http://h/$id",
        name = "Canal $id",
        logoUrl = "http://h/$id.png",
        groupTitle = group,
        stableKey = "k$id",
    )

    private class FakeCatalog(
        var favorites: List<Channel> = emptyList(),
        var recents: List<Channel> = emptyList(),
        var groups: List<ChannelGroup> = emptyList(),
        var marked: Set<String> = emptySet(),
        var byGroup: Map<String, List<Channel>> = emptyMap(),
        var found: List<Channel> = emptyList(),
    ) : AutoCatalog {
        override suspend fun favorites() = favorites

        override suspend fun recents() = recents

        override suspend fun groups() = groups

        override suspend fun markedVodTitles() = marked

        override suspend fun channelsOf(group: String) = byGroup[group].orEmpty()

        override suspend fun search(query: String) = found

        override fun changes(): Flow<String> = emptyFlow()
    }

    private fun group(
        title: String,
        hidden: Boolean = false,
        videos: Int = 0,
    ) = ChannelGroup(1, title, 0, hidden, channelCount = 3, videoCount = videos)

    @Test
    fun `the root has the three tabs as browsable folders`() =
        runTest {
            val library = AutoLibrary(FakeCatalog())
            val root = library.children(AutoLibrary.ROOT, labels, 0, 50)!!

            assertEquals(listOf("Favoritos", "Recientes", "Grupos"), root.map { it.mediaMetadata.title.toString() })
            assertTrue(root.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.isPlayable == false })
            assertEquals(2, library.children(AutoLibrary.ROOT, labels, 0, 50, rootLimit = 2)!!.size)
        }

    @Test
    fun `channels are playable items with their id, name and logo`() =
        runTest {
            val library = AutoLibrary(FakeCatalog(favorites = listOf(channel(7))))
            val item = library.children(AutoLibrary.FAVORITES, labels, 0, 50)!!.single()

            assertEquals("7", item.mediaId)
            assertEquals("Canal 7", item.mediaMetadata.title.toString())
            assertEquals("http://h/7.png", item.mediaMetadata.artworkUri.toString())
            assertEquals(true, item.mediaMetadata.isPlayable)
            assertNull(item.localConfiguration, "the car never sees a stream URL")
        }

    @Test
    fun `hidden and vod groups are left out of the groups tab`() =
        runTest {
            val catalog =
                FakeCatalog(
                    groups =
                        listOf(
                            group("Nacionales"),
                            group("Oculto", hidden = true),
                            group("SER Spanish", videos = 10),
                            group("Marcado"),
                            group("Deportes"),
                        ),
                    marked = setOf("Marcado"),
                )
            val groups = AutoLibrary(catalog).children(AutoLibrary.GROUPS, labels, 0, 50)!!

            assertEquals(listOf("Nacionales", "Deportes"), groups.map { it.mediaMetadata.title.toString() })
            assertEquals(AutoLibrary.GROUP_PREFIX + "Nacionales", groups.first().mediaId)
        }

    @Test
    fun `lists are paged as the car asks and unknown nodes are an error`() =
        runTest {
            val many = (1L..25L).map { channel(it) }
            val library = AutoLibrary(FakeCatalog(byGroup = mapOf("G" to many)))
            val node = AutoLibrary.GROUP_PREFIX + "G"

            assertEquals((11L..20L).map { it.toString() }, library.children(node, labels, 1, 10)!!.map { it.mediaId })
            assertEquals(5, library.children(node, labels, 2, 10)!!.size)
            assertTrue(library.children(node, labels, 3, 10)!!.isEmpty())
            assertNull(library.children("auto:nope", labels, 0, 10))
        }

    @Test
    fun `a channel chosen in the car is queued with the list it came from`() =
        runTest {
            val group = (1L..5L).map { channel(it) }
            val library = AutoLibrary(FakeCatalog(favorites = listOf(channel(9)), byGroup = mapOf("G" to group)))
            library.children(AutoLibrary.GROUP_PREFIX + "G", labels, 0, 50)
            library.children(AutoLibrary.FAVORITES, labels, 0, 50)

            val (queue, index) = library.queueFor(3)!!
            assertEquals(listOf(1L, 2L, 3L, 4L, 5L), queue.map { it.id })
            assertEquals(2, index)
            assertEquals(listOf(9L), library.queueFor(9)!!.first.map { it.id })
            assertNull(library.queueFor(42))
        }

    private fun named(
        id: Long,
        name: String,
        url: String = "http://h/$id",
    ) = channel(id).copy(name = name, streamUrl = url)

    @Test
    fun `a spoken channel picks the closest name and queues the other results`() =
        runTest {
            val found = listOf(named(1, "La 1 HD"), named(2, "La 1"), named(3, "Antena 3"))
            val (queue, index) = AutoLibrary(FakeCatalog(found = found)).bestMatch("la 1")!!

            assertEquals(listOf(1L, 2L, 3L), queue.map { it.id })
            assertEquals(1, index, "the exact name wins over the HD variant")
        }

    @Test
    fun `without an exact name the one that starts like it wins, then the first result`() =
        runTest {
            val found = listOf(named(1, "Canal Sur"), named(2, "Cuatro HD"))
            assertEquals(1, AutoLibrary(FakeCatalog(found = found)).bestMatch("cuatro")!!.second)
            assertEquals(0, AutoLibrary(FakeCatalog(found = found)).bestMatch("deportes")!!.second)
        }

    @Test
    fun `movies and series are not played by voice and nothing found is null`() =
        runTest {
            val found = listOf(named(1, "Mujer S01 E01", "http://h/series/u/p/1.mp4"))
            assertNull(AutoLibrary(FakeCatalog(found = found)).bestMatch("mujer"))
        }

    @Test
    fun `an empty request resumes the last channel watched`() =
        runTest {
            val library = AutoLibrary(FakeCatalog(recents = listOf(named(4, "Radio"), named(5, "Otra"))))
            val (queue, index) = library.bestMatch("")!!

            assertEquals(4L, queue[index].id)
            assertNull(AutoLibrary(FakeCatalog()).bestMatch(" "))
        }

    @Test
    fun `search results in the car are playable channels`() =
        runTest {
            val found = listOf(named(1, "La 1"), named(2, "Peli", "http://h/movie/u/p/2.mkv"))
            val results = AutoLibrary(FakeCatalog(found = found)).search("la")

            assertEquals(listOf("1"), results.map { it.mediaId })
        }

    @Test
    fun `favorites and recents leave out movies, episodes and marked vod groups`() =
        runTest {
            val catalog =
                FakeCatalog(
                    favorites =
                        listOf(
                            named(1, "La 1"),
                            named(2, "Mujer S01 E01", "http://h/series/u/p/2.mp4"),
                            channel(3, group = "Marcado"),
                        ),
                    recents = listOf(named(4, "Peli", "http://h/movie/u/p/4.mkv"), named(5, "Radio")),
                    marked = setOf("Marcado"),
                )
            val library = AutoLibrary(catalog)

            assertEquals(listOf("1"), library.children(AutoLibrary.FAVORITES, labels, 0, 50)!!.map { it.mediaId })
            assertEquals(listOf("5"), library.children(AutoLibrary.RECENTS, labels, 0, 50)!!.map { it.mediaId })
            assertEquals(5L, library.bestMatch("")!!.let { (queue, index) -> queue[index].id })
        }

    @Test
    fun `the car can subscribe to every node of the tree and nothing else`() {
        listOf(
            AutoLibrary.ROOT,
            AutoLibrary.FAVORITES,
            AutoLibrary.RECENTS,
            AutoLibrary.GROUPS,
            "auto:group:Nacionales",
        ).forEach { assertTrue(AutoLibrary.isNode(it), it) }
        assertTrue(!AutoLibrary.isNode("42"))
        assertTrue(!AutoLibrary.isNode("auto:other"))
    }
}
