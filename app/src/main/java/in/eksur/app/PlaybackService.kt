package `in`.eksur.app

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * EkSur native playback service (Stage 1 spike).
 *
 * One ExoPlayer inside a MediaSessionService: this is what keeps music
 * playing in the background / lock screen and generates the media
 * notification. The same service becomes the EkSurPlayer plugin core
 * in later stages, so this code is written to be reused, not thrown away.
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

        player.setMediaItems(testTracks())
        player.prepare()

        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // Sticky: if the system/OEM kills us while playing, come back.
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        // If music is playing, keep the service (and playback) alive
        // even when the app is swiped away from recents.
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun testTracks(): List<MediaItem> = listOf(
        track(
            "spike-1",
            "Jazz in Paris",
            "EkSur Spike Test 1",
            "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3"
        ),
        track(
            "spike-2",
            "SoundHelix Song 1",
            "EkSur Spike Test 2",
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"
        ),
        track(
            "spike-3",
            "SoundHelix Song 2",
            "EkSur Spike Test 3",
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
                    .build()
            )
            .build()
}
