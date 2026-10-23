package io.github.hanryu27.openiptv.core.parser.xtream

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeToSequence
import java.io.InputStream

/**
 * Parser tolerante del catálogo de películas y series de Xtream (F4b): `get_vod_streams`, `get_vod_info`,
 * `get_series` y `get_series_info`. Las categorías son las mismas que las del directo
 * (`XtreamParser.parseCategories`).
 */
object XtreamCatalogParser {
    /** Lee `get_vod_streams` en streaming. Mismas reglas que [parseLiveStreams]. */
    @OptIn(ExperimentalSerializationApi::class)
    fun parseVodStreams(input: InputStream): Sequence<XtreamVodStream> {
        val stream = XtreamJson.withoutBom(input)
        if (!XtreamJson.startsWithArray(stream)) return emptySequence()
        return XtreamJson.json
            .decodeToSequence<RawItem>(stream, DecodeSequenceMode.ARRAY_WRAPPED)
            .mapNotNull { it.toVod() }
            .constrainOnce()
    }

    /** Lee `get_series` en streaming. */
    @OptIn(ExperimentalSerializationApi::class)
    fun parseSeries(input: InputStream): Sequence<XtreamSeries> {
        val stream = XtreamJson.withoutBom(input)
        if (!XtreamJson.startsWithArray(stream)) return emptySequence()
        return XtreamJson.json
            .decodeToSequence<RawItem>(stream, DecodeSequenceMode.ARRAY_WRAPPED)
            .mapNotNull { it.toSeries() }
            .constrainOnce()
    }

    /** Lee `get_vod_info`. Devuelve `null` si la respuesta no es una ficha. */
    fun parseVodInfo(input: InputStream): XtreamVodInfo? {
        val root = XtreamJson.readObject(input) ?: return null
        val info = root["info"] as? JsonObject ?: return null
        val data = root["movie_data"] as? JsonObject
        return XtreamVodInfo(
            streamId = data?.get("stream_id").number(),
            name = data?.get("name").text() ?: info["name"].text(),
            posterUrl = info["movie_image"].text() ?: info["cover_big"].text(),
            backdropUrl = info["backdrop_path"].list().firstOrNull(),
            plot = info["plot"].text() ?: info["description"].text(),
            cast = info["cast"].text() ?: info["actors"].text(),
            director = info["director"].text(),
            genre = info["genre"].text(),
            releaseDate = info["releasedate"].text() ?: info["release_date"].text(),
            duration = info["duration"].text(),
            rating = info["rating"].text(),
            extension = data?.get("container_extension").text(),
        )
    }

    /**
     * Lee `get_series_info`. Los episodios llegan agrupados por temporada, como objeto (`{"1":[...]}`) o como lista
     * de listas según el servidor; el número de temporada se toma de la clave o del propio episodio.
     */
    fun parseSeriesInfo(input: InputStream): XtreamSeriesInfo? {
        val root = XtreamJson.readObject(input) ?: return null
        val info = root["info"] as? JsonObject
        val episodes = ArrayList<XtreamEpisode>()
        when (val raw = root["episodes"]) {
            is JsonObject -> raw.forEach { (season, list) -> collectEpisodes(list, season.toIntOrNull(), episodes) }
            is JsonArray -> raw.forEachIndexed { index, list -> collectEpisodes(list, index + 1, episodes) }
            else -> Unit
        }
        if (info == null && episodes.isEmpty()) return null
        return XtreamSeriesInfo(
            name = info?.get("name").text(),
            coverUrl = info?.get("cover").text(),
            plot = info?.get("plot").text(),
            cast = info?.get("cast").text(),
            genre = info?.get("genre").text(),
            releaseDate = info?.get("releaseDate").text() ?: info?.get("release_date").text(),
            rating = info?.get("rating").text(),
            episodes = episodes.sortedWith(compareBy({ it.season }, { it.number })),
        )
    }

    private fun collectEpisodes(
        list: JsonElement,
        seasonHint: Int?,
        out: MutableList<XtreamEpisode>,
    ) {
        val array = list as? JsonArray ?: return
        array.mapNotNullTo(out) { (it as? JsonObject)?.toEpisode(seasonHint, out.size + 1) }
    }

    private fun JsonObject.toEpisode(
        seasonHint: Int?,
        fallbackNumber: Int,
    ): XtreamEpisode? {
        val id = this["id"].number() ?: return null
        val details = this["info"] as? JsonObject
        return XtreamEpisode(
            id = id,
            season = this["season"].number()?.toInt() ?: seasonHint ?: 1,
            number = this["episode_num"].number()?.toInt() ?: fallbackNumber,
            title = this["title"].text() ?: "",
            plot = details?.get("plot").text(),
            duration = details?.get("duration").text(),
            imageUrl = details?.get("movie_image").text(),
            extension = this["container_extension"].text(),
        )
    }

    /** Campos comunes de `get_vod_streams` y `get_series`; los que no usa cada uno se ignoran. */
    @Serializable
    private data class RawItem(
        val name: JsonElement? = null,
        @SerialName("stream_id") val streamId: JsonElement? = null,
        @SerialName("series_id") val seriesId: JsonElement? = null,
        @SerialName("stream_icon") val streamIcon: JsonElement? = null,
        val cover: JsonElement? = null,
        @SerialName("category_id") val categoryId: JsonElement? = null,
        val rating: JsonElement? = null,
        @SerialName("container_extension") val extension: JsonElement? = null,
        val plot: JsonElement? = null,
        val genre: JsonElement? = null,
        @SerialName("releaseDate") val releaseDate: JsonElement? = null,
        @SerialName("release_date") val releaseDateSnake: JsonElement? = null,
    ) {
        fun toVod(): XtreamVodStream? {
            val id = streamId.number() ?: return null
            val title = name.text() ?: return null
            return XtreamVodStream(id, title, streamIcon.text(), categoryId.text(), rating.text(), extension.text())
        }

        fun toSeries(): XtreamSeries? {
            val id = seriesId.number() ?: return null
            val title = name.text() ?: return null
            return XtreamSeries(
                seriesId = id,
                name = title,
                coverUrl = cover.text(),
                categoryId = categoryId.text(),
                plot = plot.text(),
                rating = rating.text(),
                genre = genre.text(),
                releaseDate = releaseDate.text() ?: releaseDateSnake.text(),
            )
        }
    }
}
