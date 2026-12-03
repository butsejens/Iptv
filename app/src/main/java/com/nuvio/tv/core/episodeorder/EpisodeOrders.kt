package com.nuvio.tv.core.episodeorder

import android.content.Context
import android.util.Log
import com.nuvio.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Per-series episode order (DVD, production, intended…) from TMDB episode groups.
 *
 * The chosen order only changes the season/episode numbers a stream search sends to addons, so
 * a release numbered in that order is found. Everything that tracks the episode (watched,
 * progress, Continue Watching, Trakt, Simkl) keeps the original numbers.
 */
object EpisodeOrders {

    private const val TAG = "EpisodeOrders"
    private const val PREFS = "episode_orders"
    private const val TMDB = "https://api.themoviedb.org/3"
    private const val TIMEOUT_MS = 8_000

    private val chosen = MutableStateFlow<Map<String, EpisodeOrder>>(emptyMap())
    @Volatile private var loaded = false

    /** Orders chosen per series key ("tt…" or "tmdb:…"). */
    fun chosen(context: Context): StateFlow<Map<String, EpisodeOrder>> {
        ensureLoaded(context)
        return chosen.asStateFlow()
    }

    val isAvailable: Boolean get() = BuildConfig.TMDB_API_KEY.isNotBlank()

    /** The request to send to addons: the chosen order's numbers, or the original ones. */
    fun apply(context: Context, videoId: String, season: Int?, episode: Int?): EpisodeRequest {
        val unchanged = EpisodeRequest(videoId, season, episode)
        val key = EpisodeOrderMapping.seriesKey(videoId) ?: return unchanged
        ensureLoaded(context)
        val order = chosen.value[key] ?: return unchanged
        return EpisodeOrderMapping.remap(videoId, season, episode, order)
    }

    /** The orders TMDB has for this series; empty when there are none or TMDB can't be reached. */
    suspend fun options(seriesKey: String): List<EpisodeOrderOption> = withContext(Dispatchers.IO) {
        val tmdbId = tmdbId(seriesKey) ?: return@withContext emptyList()
        get("/tv/$tmdbId/episode_groups")?.let(EpisodeOrderMapping::parseTmdbGroupList).orEmpty()
    }

    /** Fetches and saves an order. Returns false when TMDB can't be reached. */
    suspend fun choose(context: Context, seriesKey: String, option: EpisodeOrderOption): Boolean =
        withContext(Dispatchers.IO) {
            val json = get("/tv/episode_group/${option.groupId}") ?: return@withContext false
            val order = runCatching { EpisodeOrderMapping.parseTmdbGroup(json) }.getOrNull()
                ?.takeIf { it.numbers.isNotEmpty() } ?: return@withContext false
            save(context, seriesKey, order)
            true
        }

    fun clear(context: Context, seriesKey: String) = save(context, seriesKey, null)

    private fun save(context: Context, seriesKey: String, order: EpisodeOrder?) {
        ensureLoaded(context)
        val editor = prefs(context).edit()
        if (order == null) editor.remove(seriesKey) else editor.putString(seriesKey, EpisodeOrderMapping.encode(order))
        editor.apply()
        chosen.value = if (order == null) chosen.value - seriesKey else chosen.value + (seriesKey to order)
    }

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            chosen.value = prefs(context).all.mapNotNull { (key, value) ->
                (value as? String)?.let(EpisodeOrderMapping::decode)?.let { key to it }
            }.toMap()
            loaded = true
        }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun tmdbId(seriesKey: String): Int? {
        if (seriesKey.startsWith("tmdb:")) return seriesKey.removePrefix("tmdb:").toIntOrNull()
        val json = get("/find/${URLEncoder.encode(seriesKey, "UTF-8")}", "external_source=imdb_id") ?: return null
        return runCatching {
            JSONObject(json).getJSONArray("tv_results").optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }
        }.getOrNull()
    }

    private fun get(path: String, query: String = ""): String? {
        if (!isAvailable) return null
        val extra = if (query.isEmpty()) "" else "&$query"
        val connection = URL("$TMDB$path?api_key=${BuildConfig.TMDB_API_KEY}$extra").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "TMDB $path answered ${connection.responseCode}")
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (e: java.io.IOException) {
            Log.w(TAG, "TMDB $path failed: ${e.message}")
            null
        } finally {
            connection.disconnect()
        }
    }
}
