package `in`.eksur.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val image: String?,
)

/**
 * EkSur server client. Base URL is config, never scattered in UI code.
 * Guest login uses the bearer token from Stage 3; the token is stored
 * in private preferences and sent as Authorization: Bearer.
 */
class ApiClient(context: Context) {

    private val prefs = context.getSharedPreferences("eksur_auth", Context.MODE_PRIVATE)

    private fun token(): String? = prefs.getString("bearer_token", null)

    fun ensureGuestLogin(): Boolean {
        if (token() != null) return true
        val conn = open("/api/auth/sign-in/anonymous", "POST")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.outputStream.use { it.write("{}".toByteArray()) }
        val issued = conn.headerFields.entries
            .firstOrNull { it.key?.equals("set-auth-token", true) == true }
            ?.value?.firstOrNull()
        runCatching { conn.inputStream.bufferedReader().readText() }
        if (issued != null) {
            prefs.edit().putString("bearer_token", issued).apply()
            return true
        }
        return false
    }

    /** Email/password login; stores the bearer token like guest login. */
    fun loginEmail(email: String, password: String): Boolean {
        val conn = open("/api/auth/sign-in/email", "POST")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        val payload = JSONObject().put("email", email).put("password", password).toString()
        conn.outputStream.use { it.write(payload.toByteArray()) }
        val issued = conn.headerFields.entries
            .firstOrNull { it.key?.equals("set-auth-token", true) == true }
            ?.value?.firstOrNull()
        runCatching { conn.inputStream.bufferedReader().readText() }
        if (issued != null && conn.responseCode in 200..299) {
            prefs.edit().putString("bearer_token", issued)
                .putString("account_email", email).apply()
            return true
        }
        return false
    }

    fun accountEmail(): String? = prefs.getString("account_email", null)

    fun search(query: String): List<Song> {
        val body = get("/api/search?q=" + URLEncoder.encode(query, "UTF-8"))
        return parseSearch(body)
    }

    companion object {
        const val BASE_URL = "https://blu3.navneetyadav.duckdns.org"

        fun parseSearch(body: String): List<Song> {
        val tracks = JSONObject(body).optJSONArray("tracks") ?: return emptyList()
        val songs = mutableListOf<Song>()
        for (i in 0 until tracks.length()) {
            val t = tracks.getJSONObject(i)
            val artists = t.optJSONArray("artists")
            val artist = if (artists != null && artists.length() > 0) {
                artists.getJSONObject(0).optString("name")
            } else ""
            songs += Song(
                id = t.optString("videoId", t.optString("id")),
                title = t.optString("name"),
                artist = artist,
                image = t.optString("image").ifBlank { null },
            )
        }
        return songs.filter { it.id.isNotBlank() && it.title.isNotBlank() }
        }

        fun parseResolve(body: String, baseUrl: String): String? {
            val audioUrl = JSONObject(body).optString("audioUrl")
            return when {
                audioUrl.isBlank() -> null
                audioUrl.startsWith("http") -> audioUrl
                else -> baseUrl + audioUrl
            }
        }
    }

    /** Returns an absolute playable audio URL, or null when external-only. */
    fun resolve(song: Song): String? {
        ensureGuestLogin()
        val conn = open("/api/resolve", "POST")
        conn.setRequestProperty("Content-Type", "application/json")
        token()?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        conn.doOutput = true
        val payload = JSONObject()
            .put("videoId", song.id)
            .put("name", song.title)
            .put("artists", song.artist)
            .toString()
        conn.outputStream.use { it.write(payload.toByteArray()) }
        if (conn.responseCode == 401) {
            // Token expired: drop it, log in again, retry once.
            prefs.edit().remove("bearer_token").apply()
            return if (ensureGuestLogin()) resolve(song) else null
        }
        val body = try {
            conn.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
            return null
        }
        return parseResolve(body, BASE_URL)
    }

    fun lyrics(title: String, artist: String): String? {
        val path = "/api/lyrics?track=" + URLEncoder.encode(title, "UTF-8") +
            "&artist=" + URLEncoder.encode(artist, "UTF-8")
        val body = runCatching { get(path) }.getOrNull() ?: return null
        val text = JSONObject(body).optString("lyrics")
        return text.ifBlank { null }
    }

    /** YouTube/Spotify share link -> songs, via server resolve-link. */
    fun resolveLink(url: String): List<Song> {
        ensureGuestLogin()
        val conn = open("/api/resolve-link", "POST")
        conn.setRequestProperty("Content-Type", "application/json")
        token()?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        conn.doOutput = true
        conn.outputStream.use {
            it.write(JSONObject().put("url", url).toString().toByteArray())
        }
        val body = runCatching { conn.inputStream.bufferedReader().readText() }
            .getOrNull() ?: return emptyList()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val tracks = json.optJSONArray("tracks") ?: json.optJSONArray("songs")
        if (tracks != null) {
            return parseSearch(JSONObject().put("tracks", tracks).toString())
        }
        // Single-song shape: {videoId, name, artist, image}
        val id = json.optString("videoId")
        if (id.isBlank()) return emptyList()
        return listOf(
            Song(id, json.optString("name").ifBlank { "Shared song" },
                json.optString("artist"), json.optString("image").ifBlank { null })
        )
    }

    private fun get(path: String): String {
        val conn = open(path, "GET")
        token()?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        return conn.inputStream.bufferedReader().readText()
    }

    private fun open(path: String, method: String): HttpURLConnection {
        val conn = URL(BASE_URL + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        return conn
    }
}
