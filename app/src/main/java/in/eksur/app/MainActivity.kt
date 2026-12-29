package `in`.eksur.app

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/**
 * Stage 4 app shell — Solo mode is the default.
 * Home shows trending songs, search finds real songs, tapping a song
 * resolves it on the server and plays it through the native player.
 * Rooms are opt-in (Stage 6); there is no default room.
 */
class MainActivity : Activity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private lateinit var status: TextView
    private lateinit var nowPlaying: TextView
    private lateinit var playPause: Button
    private lateinit var listView: ListView
    private var songs: List<Song> = emptyList()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var api: ApiClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        api = ApiClient(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 32)
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        root.addView(label("EkSur", 36f, Color.WHITE, bold = true))
        root.addView(label("Ek sur, sab saath · Solo", 15f, Color.parseColor("#53bdeb")))
        status = label("Loading songs…", 15f, Color.parseColor("#9aa7b4"))
        status.setPadding(0, 24, 0, 16)
        root.addView(status)

        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val searchBox = EditText(this).apply {
            hint = "Search songs, artists…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7d8a99"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val searchButton = Button(this).apply {
            text = "Search"
            setOnClickListener {
                val query = searchBox.text.toString().trim()
                if (query.isNotEmpty()) loadSongs(query)
            }
        }
        searchRow.addView(searchBox)
        searchRow.addView(searchButton)
        root.addView(searchRow)

        listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setOnItemClickListener { _, _, position, _ -> songs.getOrNull(position)?.let { playSong(it) } }
        }
        root.addView(listView)

        nowPlaying = label("Nothing playing", 16f, Color.WHITE)
        nowPlaying.setPadding(0, 24, 0, 8)
        root.addView(nowPlaying)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        playPause = Button(this).apply {
            text = "▶ Play"
            setOnClickListener { togglePlay() }
        }
        controls.addView(playPause)
        root.addView(controls)
        root.addView(label("v0.3.4-stage4", 12f, Color.parseColor("#5c6a78")))
        setContentView(root)

        loadSongs("trending hindi songs")
    }

    private fun loadSongs(query: String) {
        status.text = "Loading…"
        io.execute {
            val result = runCatching {
                api.ensureGuestLogin()
                api.search(query)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { found ->
                    songs = found
                    listView.adapter = SongAdapter(found)
                    status.text = if (found.isEmpty()) "No songs found" else "Tap a song to play"
                }.onFailure {
                    status.text = "Could not load songs. Check connection."
                }
            }
        }
    }

    private inner class SongAdapter(private val items: List<Song>) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: android.view.View?, parent: ViewGroup): android.view.View {
            val view = convertView ?: layoutInflater.inflate(
                android.R.layout.simple_list_item_2, parent, false
            )
            val song = items[position]
            view.findViewById<TextView>(android.R.id.text1).apply {
                text = song.title
                setTextColor(Color.WHITE)
            }
            view.findViewById<TextView>(android.R.id.text2).apply {
                text = song.artist
                setTextColor(Color.parseColor("#9aa7b4"))
            }
            return view
        }
    }

    private fun playSong(song: Song) {
        status.text = "Resolving ${song.title}…"
        io.execute {
            val url = runCatching { api.resolve(song) }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (url == null) {
                    status.text = "This song could not be played right now."
                    return@runOnUiThread
                }
                val item = MediaItem.Builder()
                    .setUri(url)
                    .setMediaId(song.id)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(song.title)
                            .setArtist(song.artist)
                            .setAlbumTitle("EkSur")
                            .build()
                    )
                    .build()
                ContextCompat.startForegroundService(
                    this, Intent(this, PlaybackService::class.java)
                )
                controller?.apply {
                    setMediaItem(item)
                    prepare()
                    play()
                }
                status.text = "Playing"
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener({
                controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller?.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) = refresh()
                    override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        status.text = "Playback error. Try another song."
                    }
                })
                refresh()
            }, MoreExecutors.directExecutor())
        }
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onStop()
    }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            ContextCompat.startForegroundService(
                this, Intent(this, PlaybackService::class.java)
            )
            c.play()
        }
    }

    private fun refresh() {
        val c = controller ?: return
        val meta = c.currentMediaItem?.mediaMetadata
        nowPlaying.text = if (meta?.title != null) {
            "${meta.title} — ${meta.artist ?: ""}"
        } else "Nothing playing"
        playPause.text = if (c.isPlaying) "⏸ Pause" else "▶ Play"
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1
            )
        }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
}
