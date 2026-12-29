package `in`.eksur.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * EkSur native playback service (Stage 1 spike).
 *
 * One ExoPlayer inside a MediaSessionService: background / lock-screen
 * playback, media notification, Quick Settings media tile, and playback
 * resumption (pressing play in Quick Settings after the app was swiped
 * away or killed restarts the last track — the Spotify behaviour).
 * This service becomes the EkSurPlayer core in later stages.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // The server audio proxy requires login. Web sends a cookie;
        // the app must send its bearer token on every audio request,
        // otherwise the proxy returns 401 and playback errors.
        val httpFactory = DefaultHttpDataSource.Factory()
        val dataSourceFactory = DataSource.Factory {
            val token = getSharedPreferences("eksur_auth", Context.MODE_PRIVATE)
                .getString("bearer_token", null)
            if (token != null) {
                httpFactory.setDefaultRequestProperties(
                    mapOf("Authorization" to "Bearer $token")
                )
            }
            httpFactory.createDataSource()
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Restore the last real song, paused. No test tracks in the
        // real app: an empty player until the user picks a song.
        lastSongItem()?.let { item ->
            player.setMediaItem(item, savedPositionMs())
            player.prepare()
        }

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) =
                savePosition(player)
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) savePosition(player)
            }
        })

        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(object : MediaSession.Callback {
                /**
                 * Playback resumption: the system (Quick Settings media
                 * tile, Bluetooth, Android Auto) asks for the last queue
                 * when play is pressed while our process was dead.
                 */
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val item = lastSongItem()
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(
                            if (item != null) listOf(item) else emptyList(),
                            0, savedPositionMs()
                        )
                    )
                }
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            player?.let { savePosition(it) }
            stopSelf()
        }
        // Playing: keep service + playback alive after recents swipe.
        // Deliberately no super call — the default stops the service.
    }

    override fun onDestroy() {
        mediaSession?.run {
            savePosition(player)
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun savePosition(player: Player) {
        val item = player.currentMediaItem
        val editor = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_POSITION, player.currentPosition)
        val uri = item?.localConfiguration?.uri?.toString()
        if (item != null && uri != null) {
            editor.putString(KEY_URL, uri)
                .putString(KEY_ID, item.mediaId)
                .putString(KEY_TITLE, item.mediaMetadata.title?.toString())
                .putString(KEY_ARTIST, item.mediaMetadata.artist?.toString())
        }
        editor.apply()
    }

    private fun savedPositionMs(): Long =
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_POSITION, 0L)

    private fun lastSongItem(): MediaItem? {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = prefs.getString(KEY_URL, null) ?: return null
        return track(
            prefs.getString(KEY_ID, "last") ?: "last",
            prefs.getString(KEY_TITLE, "EkSur") ?: "EkSur",
            prefs.getString(KEY_ARTIST, "") ?: "",
            url
        )
    }


    private fun track(id: String, title: String, artist: String, url: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle("EkSur")
                    .setArtworkData(artworkBytes(), MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    .build()
            )
            .build()

    private val artwork: ByteArray by lazy {
        val bitmap = BitmapFactory.decodeResource(resources, R.drawable.ic_launcher_foreground)
        ByteArrayOutputStream().use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }

    private fun artworkBytes(): ByteArray = artwork

    companion object {
        private const val PREFS = "eksur_playback"
        private const val KEY_URL = "last_url"
        private const val KEY_ID = "last_id"
        private const val KEY_TITLE = "last_title"
        private const val KEY_ARTIST = "last_artist"
        private const val KEY_POSITION = "last_position_ms"
    }
}
