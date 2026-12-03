package com.nuvio.tv.core.episodeorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeOrderMappingTest {

    // Firefly's DVD order from TMDB (trimmed): the pilot "Serenity" (aired S1E11) comes first.
    private val fireflyDvd = """
        {"id":"6463b4890f3655011907aac2","name":"DVD Order","groups":[
          {"order":1,"name":"Season 1","episodes":[
            {"order":0,"season_number":1,"episode_number":11,"name":"Serenity"},
            {"order":1,"season_number":1,"episode_number":1,"name":"The Train Job"},
            {"order":2,"season_number":1,"episode_number":2,"name":"Bushwhacked"}]},
          {"order":0,"name":"Specials","episodes":[
            {"order":0,"season_number":0,"episode_number":4,"name":"Making of"}]}
        ]}
    """.trimIndent()

    @Test
    fun `parses a TMDB episode group into original to ordered numbers`() {
        val order = EpisodeOrderMapping.parseTmdbGroup(fireflyDvd)

        assertEquals("6463b4890f3655011907aac2", order.groupId)
        assertEquals("DVD Order", order.name)
        assertEquals(1 to 1, order.numbers[1 to 11])
        assertEquals(1 to 2, order.numbers[1 to 1])
        assertEquals(0 to 1, order.numbers[0 to 4])
    }

    @Test
    fun `remaps the addon video id and numbers for a mapped episode`() {
        val order = EpisodeOrderMapping.parseTmdbGroup(fireflyDvd)

        val result = EpisodeOrderMapping.remap("tt0303461:1:11", 1, 11, order)

        assertEquals(EpisodeRequest("tt0303461:1:1", 1, 1), result)
    }

    @Test
    fun `leaves an episode the order does not list unchanged`() {
        val order = EpisodeOrderMapping.parseTmdbGroup(fireflyDvd)

        val result = EpisodeOrderMapping.remap("tt0303461:1:14", 1, 14, order)

        assertEquals(EpisodeRequest("tt0303461:1:14", 1, 14), result)
    }

    @Test
    fun `takes season and episode from the video id when they are missing`() {
        val order = EpisodeOrderMapping.parseTmdbGroup(fireflyDvd)

        val result = EpisodeOrderMapping.remap("tt0303461:1:2", null, null, order)

        assertEquals(EpisodeRequest("tt0303461:1:3", 1, 3), result)
    }

    @Test
    fun `series key is the id before the season for imdb and tmdb ids only`() {
        assertEquals("tt0303461", EpisodeOrderMapping.seriesKey("tt0303461:1:11"))
        assertEquals("tmdb:1437", EpisodeOrderMapping.seriesKey("tmdb:1437:1:11"))
        assertNull(EpisodeOrderMapping.seriesKey("tt0303461"))
        assertNull(EpisodeOrderMapping.seriesKey("kitsu:1:5"))
    }

    @Test
    fun `stored order survives encode and decode`() {
        val order = EpisodeOrderMapping.parseTmdbGroup(fireflyDvd)

        val decoded = EpisodeOrderMapping.decode(EpisodeOrderMapping.encode(order))

        assertEquals(order, decoded)
    }

    @Test
    fun `decode returns null for damaged data`() {
        assertNull(EpisodeOrderMapping.decode("not json"))
    }
}
