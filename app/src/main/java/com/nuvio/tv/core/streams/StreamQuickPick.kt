package com.nuvio.tv.core.streams

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState

/**
 * What a source list shows at a glance: short labels read from the release name
 * ("4K · DV · Atmos · NL · ⚡"), and the flags the quick filters use.
 */
data class StreamQuickFacts(
    val labels: List<String>,
    val isUhd: Boolean,
    val isFullHd: Boolean,
    val isHdr: Boolean,
    val hasDutchAudio: Boolean,
    val hasDutchSubs: Boolean,
    val isCached: Boolean
) {
    companion object {
        private const val UHD = 2160
        private const val FULL_HD = 1080
        private const val HD = 720
        private val DUTCH_SUBTITLE_CODES = setOf("nl", "nld", "dut", "dutch")
        private val DUTCH_SUBS_IN_NAME = Regex("(?i)(?:^|[^a-z])(?:nl|dutch)[ ._-]?subs?(?:$|[^a-z])")

        fun of(stream: Stream): StreamQuickFacts {
            val text = listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints?.filename)
                .joinToString(" ")
            val facts = StreamRankingFacts.parse(text)
            val isHdr = "DV" in facts.visual || "HDR" in facts.visual
            val dutchAudio = "nl" in facts.languages
            val dutchSubs = DUTCH_SUBS_IN_NAME.containsMatchIn(text) ||
                stream.subtitles.any { it.lang.lowercase() in DUTCH_SUBTITLE_CODES }
            val cached = stream.debridCacheStatus?.state == StreamDebridCacheState.CACHED
            val labels = buildList {
                resolutionLabel(facts.resolution)?.let(::add)
                visualLabel(facts.visual)?.let(::add)
                audioLabel(facts.audio)?.let(::add)
                if (dutchAudio) add("NL")
                if (dutchSubs) add("NL subs")
                if (cached) add("⚡")
            }
            return StreamQuickFacts(
                labels = labels,
                isUhd = facts.resolution >= UHD,
                isFullHd = facts.resolution == FULL_HD,
                isHdr = isHdr,
                hasDutchAudio = dutchAudio,
                hasDutchSubs = dutchSubs,
                isCached = cached
            )
        }

        private fun resolutionLabel(pixels: Int): String? = when {
            pixels >= UHD -> "4K"
            pixels >= FULL_HD -> "1080p"
            pixels >= HD -> "720p"
            pixels > 0 -> "SD"
            else -> null
        }

        private fun visualLabel(visual: Set<String>): String? = when {
            "DV" in visual -> "DV"
            "HDR10_PLUS" in visual -> "HDR10+"
            "HDR" in visual -> "HDR"
            else -> null
        }

        private fun audioLabel(audio: Set<String>): String? = when {
            "ATMOS" in audio -> "Atmos"
            "TRUEHD" in audio -> "TrueHD"
            "DTS_HD" in audio -> "DTS-HD"
            "DDP" in audio -> "DD+"
            else -> null
        }
    }
}

/** The quick filters above the source list, in the order they are shown. */
enum class StreamQuickFilter(val matches: (StreamQuickFacts) -> Boolean) {
    UHD({ it.isUhd }),
    FULL_HD({ it.isFullHd }),
    HDR({ it.isHdr }),
    DUTCH_AUDIO({ it.hasDutchAudio }),
    DUTCH_SUBS({ it.hasDutchSubs }),
    CACHED({ it.isCached })
}

object StreamQuickPick {

    fun filter(streams: List<Stream>, active: Set<StreamQuickFilter>): List<Stream> {
        if (active.isEmpty()) return streams
        return streams.filter { stream ->
            val facts = StreamQuickFacts.of(stream)
            active.all { it.matches(facts) }
        }
    }

    /**
     * Filters that narrow the list: they keep some sources but not all. A chip that would empty
     * the list, or change nothing, is not offered.
     */
    fun availableFilters(streams: List<Stream>): List<StreamQuickFilter> {
        val facts = streams.map(StreamQuickFacts::of)
        return StreamQuickFilter.entries.filter { filter -> facts.any(filter.matches) && !facts.all(filter.matches) }
    }

    /**
     * The source to play: the first one already in the debrid cache (it starts at once), otherwise
     * the top of the list, which is already sorted by the user's own quality and ranking settings.
     */
    fun best(streams: List<Stream>): Stream? =
        streams.firstOrNull { StreamQuickFacts.of(it).isCached } ?: streams.firstOrNull()

    fun bestFirst(streams: List<Stream>): List<Stream> {
        val best = best(streams) ?: return streams
        val index = streams.indexOf(best)
        if (index <= 0) return streams
        return listOf(best) + streams.subList(0, index) + streams.subList(index + 1, streams.size)
    }
}
