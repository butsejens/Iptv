package com.nuvio.tv.core.streams

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import com.nuvio.tv.domain.model.Subtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamQuickPickTest {

    private fun stream(
        title: String,
        cached: Boolean = false,
        subtitles: List<Subtitle> = emptyList()
    ) = Stream(
        name = "Addon",
        title = title,
        description = null,
        url = "https://example.com/${title.hashCode()}",
        ytId = null,
        infoHash = null,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = null,
        addonName = "Addon",
        addonLogo = null,
        subtitles = subtitles,
        debridCacheStatus = if (cached) StreamDebridCacheStatus("rd", "RD", StreamDebridCacheState.CACHED) else null
    )

    private val uhdDv = stream("Movie.2024.2160p.WEB-DL.DV.HDR.Atmos.HEVC-GRP")
    private val fhdDutch = stream("Movie.2024.1080p.BluRay.NL.DDP5.1.x264-GRP")
    private val hd = stream("Movie.2024.720p.WEBRip.x264-GRP")
    private val nlSubbed = stream("Movie 2024 1080p WEB-DL NLsubs")

    @Test
    fun `facts read resolution, picture, audio and language from the release name`() {
        val facts = StreamQuickFacts.of(uhdDv)

        assertEquals(listOf("4K", "DV", "Atmos"), facts.labels)
        assertTrue(facts.isUhd)
        assertTrue(facts.isHdr)
        assertFalse(facts.hasDutchAudio)
    }

    @Test
    fun `dutch audio and dutch subtitles are told apart`() {
        assertTrue(StreamQuickFacts.of(fhdDutch).hasDutchAudio)
        assertFalse(StreamQuickFacts.of(fhdDutch).hasDutchSubs)
        assertTrue(StreamQuickFacts.of(nlSubbed).hasDutchSubs)
        assertFalse(StreamQuickFacts.of(nlSubbed).hasDutchAudio)
    }

    @Test
    fun `a dutch subtitle track the source provides counts as dutch subs`() {
        val subtitle = Subtitle(id = "1", url = "https://example.com/s.srt", lang = "nld", addonName = "Addon", addonLogo = null)

        assertTrue(StreamQuickFacts.of(stream("Movie.1080p", subtitles = listOf(subtitle))).hasDutchSubs)
    }

    @Test
    fun `labels list dutch audio, dutch subs and cache last`() {
        val labels = StreamQuickFacts.of(stream("Show.S01E01.1080p.NL.NLsubs", cached = true)).labels

        assertEquals(listOf("1080p", "NL", "NL subs", "⚡"), labels)
    }

    @Test
    fun `filters keep only sources that match every chosen filter`() {
        val all = listOf(uhdDv, fhdDutch, hd, nlSubbed)

        assertEquals(listOf(fhdDutch, nlSubbed), StreamQuickPick.filter(all, setOf(StreamQuickFilter.FULL_HD)))
        assertEquals(listOf(fhdDutch), StreamQuickPick.filter(all, setOf(StreamQuickFilter.FULL_HD, StreamQuickFilter.DUTCH_AUDIO)))
        assertEquals(all, StreamQuickPick.filter(all, emptySet()))
    }

    @Test
    fun `only filters that at least one source matches are offered`() {
        val offered = StreamQuickPick.availableFilters(listOf(fhdDutch, hd))

        assertEquals(listOf(StreamQuickFilter.FULL_HD, StreamQuickFilter.DUTCH_AUDIO), offered)
    }

    @Test
    fun `a filter every source matches is not offered`() {
        val offered = StreamQuickPick.availableFilters(listOf(fhdDutch, nlSubbed))

        assertFalse(StreamQuickFilter.FULL_HD in offered)
    }

    @Test
    fun `best is the first cached source in the list order`() {
        val cachedHd = stream("Movie.720p", cached = true)

        assertEquals(cachedHd, StreamQuickPick.best(listOf(uhdDv, cachedHd, fhdDutch)))
    }

    @Test
    fun `best falls back to the top of the list when nothing is cached`() {
        assertEquals(uhdDv, StreamQuickPick.best(listOf(uhdDv, fhdDutch)))
        assertNull(StreamQuickPick.best(emptyList()))
    }

    @Test
    fun `best first moves the best source to the top and keeps the rest in order`() {
        val cachedHd = stream("Movie.720p", cached = true)

        assertEquals(listOf(cachedHd, uhdDv, fhdDutch), StreamQuickPick.bestFirst(listOf(uhdDv, cachedHd, fhdDutch)))
    }
}
