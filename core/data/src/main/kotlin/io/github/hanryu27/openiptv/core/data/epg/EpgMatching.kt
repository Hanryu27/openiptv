package io.github.hanryu27.openiptv.core.data.epg

import io.github.hanryu27.openiptv.core.data.db.EpgCandidateRow
import io.github.hanryu27.openiptv.core.data.db.EpgChannelEntity
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import java.util.Locale

/** Separa los nombres de un canal de la guía guardados en una sola columna. */
internal const val NAME_SEPARATOR = "\n"

/**
 * Emparejado de canales de la lista con canales de la guía (REQ-EPG-04): por `tvg-id` igual al `id` del canal de la
 * guía (exacto y, si no, sin distinguir mayúsculas) y, si no hay, por nombre normalizado.
 */
internal object EpgNames {
    private val QUALITY_SUFFIX = Regex("(uhd|fhd|hevc|h265|4k|hd|sd)$")

    /** Minúsculas, sin tildes ni signos ni espacios: `La 1 (HD)` → `la1hd`. */
    fun key(name: String): String = name.normalizeForSearch().filter { it.isLetterOrDigit() }

    /**
     * Claves con las que buscar un nombre: la completa y, después, la que resulta de quitar las etiquetas de calidad
     * del final (`la1hd` → `la1`), porque la guía suele nombrar el canal sin ellas.
     */
    fun keys(name: String): List<String> {
        val full = key(name)
        var stripped = full
        while (true) {
            val next = QUALITY_SUFFIX.replace(stripped, "")
            if (next == stripped) break
            stripped = next
        }
        return listOf(full, stripped).filter { it.isNotEmpty() }.distinct()
    }

    fun lower(id: String): String = id.lowercase(Locale.ROOT)
}

/**
 * Decide, mientras se lee el XMLTV, qué canales de la guía interesan: los que emparejan con algún canal de la lista.
 * Así no se guardan los programas de los demás (una guía puede traer miles de canales que el usuario no tiene).
 */
internal class EpgMatcher(
    candidates: List<EpgCandidateRow>,
) {
    private val ids = HashSet<String>()
    private val lowerIds = HashSet<String>()
    private val names = HashSet<String>()

    init {
        for (candidate in candidates) {
            candidate.tvgId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                ids += it
                lowerIds += EpgNames.lower(it)
            }
            candidate.tvgName?.let { names += EpgNames.keys(it) }
            names += EpgNames.keys(candidate.name)
        }
    }

    fun wants(
        xmltvId: String,
        displayNames: List<String>,
    ): Boolean =
        xmltvId in ids ||
            EpgNames.lower(xmltvId) in lowerIds ||
            displayNames.any { name -> EpgNames.keys(name).any { it in names } }
}

/** Calcula a qué canal de la guía corresponde cada canal de la lista. */
internal object EpgLinking {
    /** `id` del canal de la lista → `id` del canal de la guía; los que no emparejan no aparecen. */
    fun link(
        candidates: List<EpgCandidateRow>,
        epgChannels: List<EpgChannelEntity>,
    ): Map<Long, Long> {
        val byId = HashMap<String, Long>()
        val byLowerId = HashMap<String, Long>()
        val byName = HashMap<String, Long>()
        for (channel in epgChannels) {
            byId.putIfAbsent(channel.xmltvId, channel.id)
            byLowerId.putIfAbsent(EpgNames.lower(channel.xmltvId), channel.id)
        }
        // Las claves completas se registran antes que las recortadas para que ganen en caso de empate.
        val keyed = epgChannels.map { it.id to channelKeys(it) }
        for ((id, keys) in keyed) keys.first.forEach { byName.putIfAbsent(it, id) }
        for ((id, keys) in keyed) keys.second.forEach { byName.putIfAbsent(it, id) }

        val result = HashMap<Long, Long>()
        for (candidate in candidates) {
            val tvgId = candidate.tvgId?.trim().orEmpty()
            val match =
                tvgId.takeIf { it.isNotEmpty() }?.let { byId[it] ?: byLowerId[EpgNames.lower(it)] }
                    ?: nameKeys(candidate).firstNotNullOfOrNull { byName[it] }
            if (match != null) result[candidate.id] = match
        }
        return result
    }

    private fun nameKeys(candidate: EpgCandidateRow): List<String> =
        listOfNotNull(candidate.tvgName, candidate.name).flatMap { EpgNames.keys(it) }

    /** Claves completas y claves recortadas de todos los nombres de un canal de la guía. */
    private fun channelKeys(channel: EpgChannelEntity): Pair<List<String>, List<String>> {
        val names = channel.displayName.split(NAME_SEPARATOR).filter { it.isNotBlank() }
        val full = names.map { EpgNames.key(it) }.filter { it.isNotEmpty() }
        val stripped = names.flatMap { EpgNames.keys(it) }.filter { it !in full }
        return full to stripped
    }
}
