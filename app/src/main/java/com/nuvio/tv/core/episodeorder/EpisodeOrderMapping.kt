package com.nuvio.tv.core.episodeorder

import org.json.JSONArray
import org.json.JSONObject

/** One alternative order a series offers (DVD, production, intended…), as TMDB lists it. */
data class EpisodeOrderOption(val groupId: String, val name: String, val episodeCount: Int)

/**
 * A chosen order: the series' own (original) season/episode numbers mapped to the numbers the
 * episode has in this order. Only the numbers sent to stream addons change; watched status,
 * progress and Trakt keep using the original episode.
 */
data class EpisodeOrder(
    val groupId: String,
    val name: String,
    val numbers: Map<Pair<Int, Int>, Pair<Int, Int>>
)

/** What a stream search asks the addons for. */
data class EpisodeRequest(val videoId: String, val season: Int?, val episode: Int?)

object EpisodeOrderMapping {

    private const val TMDB_PREFIX = "tmdb:"

    /** "tt0303461:1:11" → "tt0303461", "tmdb:1437:1:11" → "tmdb:1437"; other ids → null. */
    fun seriesKey(videoId: String): String? {
        val parts = videoId.split(':')
        return when {
            parts.size == 3 && parts[0].startsWith("tt") -> parts[0]
            parts.size == 4 && parts[0] == "tmdb" -> "$TMDB_PREFIX${parts[1]}"
            else -> null
        }
    }

    fun remap(videoId: String, season: Int?, episode: Int?, order: EpisodeOrder): EpisodeRequest {
        val unchanged = EpisodeRequest(videoId, season, episode)
        val series = seriesKey(videoId) ?: return unchanged
        val idNumbers = videoId.removePrefix("$series:").split(':')
        val s = season ?: idNumbers.getOrNull(0)?.toIntOrNull() ?: return unchanged
        val e = episode ?: idNumbers.getOrNull(1)?.toIntOrNull() ?: return unchanged
        val (newSeason, newEpisode) = order.numbers[s to e] ?: return unchanged
        return EpisodeRequest("$series:$newSeason:$newEpisode", newSeason, newEpisode)
    }

    /** TMDB `GET /tv/episode_group/{id}`: each group's `order` is the season, an episode's `order` its place. */
    fun parseTmdbGroup(json: String): EpisodeOrder {
        val root = JSONObject(json)
        val numbers = HashMap<Pair<Int, Int>, Pair<Int, Int>>()
        val groups = root.optJSONArray("groups") ?: JSONArray()
        for (g in 0 until groups.length()) {
            val group = groups.getJSONObject(g)
            val season = group.optInt("order", g)
            val episodes = group.optJSONArray("episodes") ?: continue
            for (i in 0 until episodes.length()) {
                val ep = episodes.getJSONObject(i)
                val original = ep.optInt("season_number", -1) to ep.optInt("episode_number", -1)
                if (original.first < 0 || original.second < 0) continue
                numbers.putIfAbsent(original, season to ep.optInt("order", i) + 1)
            }
        }
        return EpisodeOrder(root.optString("id"), root.optString("name"), numbers)
    }

    /** TMDB `GET /tv/{id}/episode_groups`. */
    fun parseTmdbGroupList(json: String): List<EpisodeOrderOption> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { results.getJSONObject(it) }
            .filter { it.optInt("episode_count") > 0 }
            .map { EpisodeOrderOption(it.optString("id"), it.optString("name"), it.optInt("episode_count")) }
    }

    fun encode(order: EpisodeOrder): String {
        val map = JSONArray()
        order.numbers.forEach { (from, to) -> map.put(JSONArray(listOf(from.first, from.second, to.first, to.second))) }
        return JSONObject().put("g", order.groupId).put("n", order.name).put("m", map).toString()
    }

    fun decode(stored: String): EpisodeOrder? = runCatching {
        val root = JSONObject(stored)
        val map = root.getJSONArray("m")
        val numbers = (0 until map.length()).associate {
            val row = map.getJSONArray(it)
            (row.getInt(0) to row.getInt(1)) to (row.getInt(2) to row.getInt(3))
        }
        EpisodeOrder(root.getString("g"), root.getString("n"), numbers)
    }.getOrNull()
}
