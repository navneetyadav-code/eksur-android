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
import androidx.media3.exoplayer.ExoPlayer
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
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Restore where the user left off, paused. Pressing play anywhere
        // (app, notification, Quick Settings tile, headset) resumes here.
        val (index, positionMs) = savedPosition()
        player.setMediaItems(testTracks(), index, positionMs)
        player.prepare()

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
                    val (savedIndex, savedPos) = savedPosition()
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(
                            testTracks(), savedIndex, savedPos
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
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_INDEX, player.currentMediaItemIndex)
            .putLong(KEY_POSITION, player.currentPosition)
            .apply()
    }

    private fun savedPosition(): Pair<Int, Long> {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val index = prefs.getInt(KEY_INDEX, 0).coerceIn(0, testTracks().lastIndex)
        return index to prefs.getLong(KEY_POSITION, 0L)
    }

    private fun testTracks(): List<MediaItem> = listOf(
        track(
            "spike-1", "Jazz in Paris", "EkSur Spike Test 1",
            "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3"
        ),
        track(
            "spike-2", "SoundHelix Song 1", "EkSur Spike Test 2",
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"
        ),
        track(
            "spike-3", "SoundHelix Song 2", "EkSur Spike Test 3",
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3"
        )
    )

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
        private const val KEY_INDEX = "last_index"
        private const val KEY_POSITION = "last_position_ms"
    }
}
