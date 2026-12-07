package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LrclibTrack(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Double,
    val instrumental: Boolean,
    val syncedLyrics: String?,
    val plainLyrics: String?
) {
    val hasSyncedLyrics: Boolean get() = !syncedLyrics.isNullOrBlank()
    val hasAnyLyrics: Boolean get() = hasSyncedLyrics || !plainLyrics.isNullOrBlank()
}

/**
 * Real LRCLIB (https://lrclib.net) public lyrics search client.
 * Fetches synced `.lrc` lyrics (and plain lyrics fallback) by artist & song title with no API key required.
 */
class LrclibRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun searchLyrics(
        query: String,
        artistName: String = "",
        trackName: String = ""
    ): Result<List<LrclibTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            val cleanArtist = artistName.trim()
            val cleanTrack = trackName.trim()
            require(cleanQuery.isNotBlank() || cleanTrack.isNotBlank()) {
                "Masukkan judul lagu atau nama penyanyi terlebih dahulu."
            }

            val urlBuilder = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            if (cleanQuery.isNotBlank()) {
                urlBuilder.addQueryParameter("q", cleanQuery)
            } else {
                if (cleanTrack.isNotBlank()) urlBuilder.addQueryParameter("track_name", cleanTrack)
                if (cleanArtist.isNotBlank()) urlBuilder.addQueryParameter("artist_name", cleanArtist)
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "KinetiCode-Android/1.0 (https://lrclib.net)")
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("LRCLIB mengembalikan HTTP ${resp.code}.")
                }
                val bodyStr = resp.body?.string().orEmpty()
                parseSearchResponse(bodyStr)
            }
        }
    }

    suspend fun searchPlainLyricsOvh(query: String): Result<List<LrclibTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            require(cleanQuery.isNotBlank()) { "Masukkan judul lagu atau nama penyanyi terlebih dahulu." }

            val suggestUrl = "https://api.lyrics.ovh/suggest/${encodePathSegment(cleanQuery)}"
            val req = Request.Builder()
                .url(suggestUrl)
                .header("User-Agent", "KinetiCode-Android/1.0")
                .header("Accept", "application/json")
                .get()
                .build()

            val candidates = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Lyrics.ovh mengembalikan HTTP ${resp.code}.")
                val raw = resp.body?.string().orEmpty()
                val root = JSONObject(raw)
                val data = root.optJSONArray("data") ?: JSONArray()
                val seen = HashSet<String>()
                val list = mutableListOf<Triple<Long, String, Pair<String, Double>>>()
                for (i in 0 until minOf(data.length(), 8)) {
                    val item = data.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim()
                    val artist = item.optJSONObject("artist")?.optString("name", "")?.trim().orEmpty()
                    val duration = item.optDouble("duration", 0.0)
                    val id = item.optLong("id", i.toLong())
                    if (title.isBlank() || artist.isBlank()) continue
                    val key = "${artist.lowercase()}|${title.lowercase()}"
                    if (seen.add(key)) {
                        list.add(Triple(id, title, artist to duration))
                    }
                }
                list.take(5)
            }

            coroutineScope {
                candidates.map { (id, title, artistDur) ->
                    val (artist, duration) = artistDur
                    async(Dispatchers.IO) {
                        val lyricsUrl = "https://api.lyrics.ovh/v1/${encodePathSegment(artist)}/${encodePathSegment(title)}"
                        val lyrReq = Request.Builder()
                            .url(lyricsUrl)
                            .header("User-Agent", "KinetiCode-Android/1.0")
                            .header("Accept", "application/json")
                            .get()
                            .build()
                        val plain = runCatching {
                            client.newCall(lyrReq).execute().use { r ->
                                if (!r.isSuccessful) null
                                else JSONObject(r.body?.string().orEmpty())
                                    .optString("lyrics", "")
                                    .trim()
                                    .takeIf { it.isNotBlank() }
                            }
                        }.getOrNull()
                        if (plain != null) {
                            LrclibTrack(
                                id = 9_000_000_000L + id,
                                trackName = title,
                                artistName = artist,
                                albumName = "Lyrics.ovh (Lirik Polos)",
                                durationSec = duration,
                                instrumental = false,
                                syncedLyrics = null,
                                plainLyrics = plain
                            )
                        } else null
                    }
                }.awaitAll().filterNotNull()
            }
        }
    }

    private fun encodePathSegment(raw: String): String {
        return URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
    }

    companion object {
        fun parseSearchResponse(jsonString: String): List<LrclibTrack> {
            val trimmed = jsonString.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("[")) return emptyList()
            val arr = JSONArray(trimmed)
            val list = ArrayList<LrclibTrack>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                val instrumental = obj.optBoolean("instrumental", false)
                if (instrumental && synced == null && plain == null) continue
                list.add(
                    LrclibTrack(
                        id = obj.optLong("id", i.toLong()),
                        trackName = obj.optString("trackName", "").ifBlank { obj.optString("name", "Untitled") },
                        artistName = obj.optString("artistName", "Unknown Artist"),
                        albumName = obj.optString("albumName", ""),
                        durationSec = obj.optDouble("duration", 0.0),
                        instrumental = instrumental,
                        syncedLyrics = synced,
                        plainLyrics = plain
                    )
                )
            }
            // Prioritize tracks with synced .lrc timestamps first
            return list
                .filter { it.hasAnyLyrics }
                .sortedByDescending { it.hasSyncedLyrics }
        }
    }
}
