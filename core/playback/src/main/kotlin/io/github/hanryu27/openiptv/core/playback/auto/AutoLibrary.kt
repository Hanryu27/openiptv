package io.github.hanryu27.openiptv.core.playback.auto

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.catalogKindOfUrl
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Árbol de navegación de Android Auto (REQ-AUTO-02): raíz con Favoritos, Recientes y Grupos; cada grupo es una lista
 * de canales con su logo. Los canales se identifican con su id, el mismo `mediaId` que usan el móvil y la TV, así que
 * el servicio los resuelve igual. Los grupos ocultos y los de VOD (D40) no aparecen: en el coche solo hay directos.
 */
class AutoLibrary
    @Inject
    constructor(
        private val catalog: AutoCatalog,
    ) {
        /**
         * Las últimas listas abiertas en el coche, de la más antigua a la más reciente, para hacer zapping dentro de
         * la lista de donde se eligió el canal. Auto suele pedir varias pestañas a la vez: se guardan unas pocas.
         */
        private val recentLists = LinkedHashMap<String, List<Channel>>()

        /** Los textos de la raíz, que vienen de los recursos del servicio. */
        data class Labels(
            val root: String,
            val favorites: String,
            val recents: String,
            val groups: String,
        )

        fun root(labels: Labels): MediaItem = folder(ROOT, labels.root, rootExtras())

        /** Las ramas del árbol que cambian, para avisar al coche (ver [AutoCatalog.changes]). */
        fun changes(): Flow<String> = catalog.changes()

        /**
         * Hijos de [parentId], paginados como pide el coche. [rootLimit] es el máximo de pestañas que admite la raíz
         * (lo dice Android Auto en sus `LibraryParams`); `null` si no lo indica.
         */
        suspend fun children(
            parentId: String,
            labels: Labels,
            page: Int,
            pageSize: Int,
            rootLimit: Int? = null,
        ): List<MediaItem>? {
            val all =
                when {
                    parentId == ROOT ->
                        listOf(
                            folder(FAVORITES, labels.favorites),
                            folder(RECENTS, labels.recents),
                            folder(GROUPS, labels.groups),
                        ).take(rootLimit?.coerceAtLeast(1) ?: Int.MAX_VALUE)
                    parentId == FAVORITES -> listed(parentId, live(catalog.favorites()))
                    parentId == RECENTS -> listed(parentId, live(catalog.recents()))
                    parentId == GROUPS -> liveGroups().map { folder(GROUP_PREFIX + it, it.trim().ifEmpty { "—" }) }
                    parentId.startsWith(GROUP_PREFIX) ->
                        listed(parentId, catalog.channelsOf(parentId.removePrefix(GROUP_PREFIX)))
                    else -> return null
                }
            return page(all, page, pageSize)
        }

        /**
         * La cola con la que se reproduce [channelId] elegido en el coche: los canales de la lista de donde se eligió
         * (como mucho [QUEUE_SIDE] a cada lado), para que anterior y siguiente cambien de canal. Si no se conoce, solo
         * ese canal.
         */
        fun queueFor(channelId: Long): Pair<List<Channel>, Int>? {
            val list = recentLists.values.lastOrNull { list -> list.any { it.id == channelId } } ?: return null
            val index = list.indexOfFirst { it.id == channelId }
            val from = (index - QUEUE_SIDE).coerceAtLeast(0)
            val to = (index + QUEUE_SIDE + 1).coerceAtMost(list.size)
            return list.subList(from, to) to index - from
        }

        /** Resultados de una búsqueda escrita o dictada en el coche, como lista de canales reproducibles. */
        suspend fun search(query: String): List<MediaItem> = listed(SEARCH, liveResults(query))

        /**
         * Lo que reproduce "Pon <canal> en OpenIPTV" (REQ-AUTO-04): el canal más parecido a [query], con el resto de
         * resultados como cola. Sin consulta (solo "Pon OpenIPTV") se reanuda el último canal visto. `null` si no hay
         * ninguno.
         */
        suspend fun bestMatch(query: String): Pair<List<Channel>, Int>? {
            if (query.isBlank()) {
                return live(catalog.recents()).takeIf { it.isNotEmpty() }?.let {
                    it.take(QUEUE_SIDE) to
                        0
                }
            }
            val results = liveResults(query).take(QUEUE_SIDE)
            if (results.isEmpty()) return null
            val wanted = query.normalizeForSearch()
            val names = results.map { it.name.normalizeForSearch() }
            val index =
                names.indexOf(wanted).takeIf { it >= 0 }
                    ?: names.indexOfFirst { it.startsWith(wanted) }.takeIf { it >= 0 }
                    ?: names.indexOfFirst { wanted in it }.takeIf { it >= 0 }
                    ?: 0
            return results to index
        }

        private suspend fun liveResults(query: String): List<Channel> = live(catalog.search(query))

        /**
         * Solo canales en directo: en el coche no hay películas ni series (D40), ni siquiera si están en favoritos o
         * en recientes. Cuenta como VOD lo que tiene URL de película o de serie y lo que está en un grupo marcado.
         */
        private suspend fun live(channels: List<Channel>): List<Channel> {
            val marked = catalog.markedVodTitles()
            return channels.filter { catalogKindOfUrl(it.streamUrl) == null && it.groupTitle !in marked }
        }

        private suspend fun liveGroups(): List<String> {
            val marked = catalog.markedVodTitles()
            return catalog
                .groups()
                .filter { !it.hidden && !it.isVod(marked) }
                .map { it.title }
                .distinct()
        }

        private fun listed(
            parentId: String,
            channels: List<Channel>,
        ): List<MediaItem> {
            val shown = channels.take(MAX_CHANNELS)
            recentLists.remove(parentId)
            recentLists[parentId] = shown
            while (recentLists.size > REMEMBERED_LISTS) recentLists.remove(recentLists.keys.first())
            return shown.map(::channel)
        }

        private fun channel(channel: Channel): MediaItem =
            MediaItem
                .Builder()
                .setMediaId(channel.id.toString())
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(channel.name)
                        .setStation(channel.name)
                        .setArtworkUri(channel.logoUrl?.toUri())
                        .setIsPlayable(true)
                        .setIsBrowsable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                        .build(),
                ).build()

        private fun folder(
            id: String,
            title: String,
            extras: Bundle? = null,
        ): MediaItem =
            MediaItem
                .Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(title)
                        .setIsPlayable(false)
                        .setIsBrowsable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                        .setExtras(extras)
                        .build(),
                ).build()

        /** Listas de canales como filas (el nombre se lee mejor que una rejilla de logos al volante). */
        private fun rootExtras(): Bundle =
            Bundle().apply {
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                )
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                )
            }

        private fun <T> page(
            all: List<T>,
            page: Int,
            pageSize: Int,
        ): List<T> {
            if (pageSize <= 0 || page < 0) return all
            val from = page.toLong() * pageSize
            if (from >= all.size) return emptyList()
            return all.subList(from.toInt(), (from + pageSize).coerceAtMost(all.size.toLong()).toInt())
        }

        companion object {
            const val ROOT = "auto:root"
            const val FAVORITES = "auto:favorites"
            const val RECENTS = "auto:recents"
            const val GROUPS = "auto:groups"
            const val GROUP_PREFIX = "auto:group:"
            private const val SEARCH = "auto:search"

            /** Tope de canales por lista: Auto pagina, pero una lista de miles no se recorre al volante. */
            const val MAX_CHANNELS = 500

            /** Canales a cada lado del elegido en la cola del coche. */
            const val QUEUE_SIDE = 100

            private const val REMEMBERED_LISTS = 8

            /** `true` si [parentId] es un nodo del árbol: el coche se suscribe a él para enterarse de cambios. */
            fun isNode(parentId: String): Boolean =
                parentId in setOf(ROOT, FAVORITES, RECENTS, GROUPS) || parentId.startsWith(GROUP_PREFIX)
        }
    }
