package `in`.eksur.app

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Room mode client: create/join via REST, realtime via WebSocket.
 * The socket uses a short-lived ticket (never the long-lived token
 * in a URL), same as the web client.
 */
class RoomClient(context: Context) {

    private val prefs = context.getSharedPreferences("eksur_auth", Context.MODE_PRIVATE)
    private var socket: WebSocket? = null

    interface Listener {
        fun onChat(name: String, text: String)
        fun onPlay(videoId: String, title: String, artist: String, seekToSec: Double)
        fun onPause()
        fun onStatus(text: String)
    }

    private fun token(): String? = prefs.getString("bearer_token", null)

    private fun post(path: String, payload: JSONObject): JSONObject? {
        val conn = URL(ApiClient.BASE_URL + path).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Content-Type", "application/json")
        token()?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        conn.doOutput = true
        conn.outputStream.use { it.write(payload.toString().toByteArray()) }
        val body = runCatching { conn.inputStream.bufferedReader().readText() }.getOrNull()
            ?: return null
        return runCatching { JSONObject(body) }.getOrNull()
    }

    /** Returns the room code, or null on failure. */
    fun createRoom(name: String): String? {
        val res = post("/api/rooms", JSONObject().put("name", name)) ?: return null
        return res.optJSONObject("room")?.optString("code")?.ifBlank { null }
    }

    fun joinRoom(code: String): Boolean {
        val res = post("/api/rooms/${code.uppercase()}/join", JSONObject()) ?: return false
        return !res.has("error")
    }

    fun connect(code: String, listener: Listener) {
        val ticketRes = post(
            "/api/ws-ticket",
            JSONObject().put("roomCode", code.uppercase())
        )
        val ticket = ticketRes?.optString("ticket")?.ifBlank { null }
        if (ticket == null) {
            listener.onStatus("Could not connect to room.")
            return
        }
        val wsUrl = ApiClient.BASE_URL.replace("https://", "wss://") +
            "/ws?room=${code.uppercase()}&ticket=$ticket"
        val client = OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
        socket = client.newWebSocket(
            Request.Builder().url(wsUrl).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    listener.onStatus("Connected to room ${code.uppercase()}")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (msg.optString("type")) {
                        "chat:message" -> {
                            val m = msg.optJSONObject("message") ?: return
                            listener.onChat(
                                m.optString("senderName", m.optString("name", "Someone")),
                                m.optString("text", m.optString("content"))
                            )
                        }
                        "play" -> listener.onPlay(
                            msg.optString("videoId"),
                            msg.optString("trackName"),
                            msg.optString("artistName"),
                            msg.optDouble("seekTo", 0.0)
                        )
                        "pause" -> listener.onPause()
                        "room:member_joined" -> listener.onStatus("Someone joined the room")
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    listener.onStatus("Room connection lost.")
                }
            }
        )
    }

    fun sendChat(text: String) {
        socket?.send(
            JSONObject().put("type", "chat:send").put("text", text).toString()
        )
    }

    fun disconnect() {
        socket?.close(1000, "leave")
        socket = null
    }
}
