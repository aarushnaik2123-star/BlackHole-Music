package com.blackhole.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Read-only Audius catalogue client.
 * Streaming is resolved through Audius' official stream endpoint; no media is copied.
 */
data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationSeconds: Int,
    val streamUrl: String,
    val permalink: String?
)

object OnlineCatalog {
    private const val AUDIUS_API = "https://api.audius.co/v1"

    suspend fun searchAudius(query: String, limit: Int = 25): List<OnlineTrack> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) return@withContext emptyList()

            val encoded = URLEncoder.encode(cleanQuery, Charsets.UTF_8.name())
            val url = URL("$AUDIUS_API/tracks/search?query=$encoded&limit=$limit")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "BlackholeMusic/0.1 Android")
            }

            try {
                val status = connection.responseCode
                val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw IllegalStateException("Audius returned HTTP $status")
                }

                val data = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
                buildList {
                    for (index in 0 until data.length()) {
                        val item = data.optJSONObject(index) ?: continue
                        val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                        val user = item.optJSONObject("user")
                        val artwork = item.optJSONObject("artwork")
                        val artworkUrl = artwork?.optString("480x480")
                            ?.takeIf { !it.isNullOrBlank() && it != "null" }
                        val duration = item.optInt("duration", 0)
                        add(
                            OnlineTrack(
                                id = id,
                                title = item.optString("title", "Unknown track"),
                                artist = user?.optString("name", "Unknown artist") ?: "Unknown artist",
                                artworkUrl = artworkUrl,
                                durationSeconds = duration,
                                streamUrl = "$AUDIUS_API/tracks/$id/stream",
                                permalink = item.optString("permalink").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
}
