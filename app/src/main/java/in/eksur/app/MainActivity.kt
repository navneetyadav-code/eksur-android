package `in`.eksur.app

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Stage 1 spike screen: deliberately minimal.
 * Its only job is to start native playback so we can verify
 * background / lock-screen / notification behaviour on a real phone.
 */
class MainActivity : Activity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private lateinit var status: TextView
    private lateinit var playPause: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(64, 160, 64, 64)
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        root.addView(text("EkSur", 44f, Color.WHITE, bold = true))
        root.addView(text("Ek sur, sab saath", 16f, Color.parseColor("#53bdeb")))
        root.addView(text("Stage 2 · Shared core · v0.2.2-stage2", 14f, Color.parseColor("#9aa7b4")))
        status = text("Connecting to player…", 18f, Color.WHITE)
        status.setPadding(0, 80, 0, 40)
        root.addView(status)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(button("⏮") { controller?.seekToPreviousMediaItem() })
        playPause = button("▶ Play") { togglePlay() }
        row.addView(playPause)
        row.addView(button("⏭") { controller?.seekToNextMediaItem() })
        root.addView(row)

        val checklist = text(
            "\nTest karo bhai:\n" +
                "1. Play dabao, gaana bajna chahiye\n" +
                "2. Phone lock karo — bajta rahe?\n" +
                "3. Notification se pause/next karo\n" +
                "4. App ko recents se swipe karo — bajta rahe?\n" +
                "5. Headphone nikalo — pause hona chahiye",
            15f, Color.parseColor("#c7d2dc")
        )
        checklist.setPadding(0, 80, 0, 0)
        root.addView(checklist)
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener({
                controller = future.get()
                controller?.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) = refresh()
                    override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
                    override fun onPlaybackStateChanged(state: Int) = refresh()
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
        if (c.isPlaying) {
            c.pause()
        } else {
            // Start as a foreground service explicitly so swiping the
            // app away from recents does not kill playback (realme/ColorOS
            // kills bound-only services on task removal).
            ContextCompat.startForegroundService(
                this, android.content.Intent(this, PlaybackService::class.java)
            )
            c.play()
        }
    }

    private fun refresh() {
        val c = controller ?: return
        val meta = c.currentMediaItem?.mediaMetadata
        status.text = when {
            meta?.title != null -> "${meta.title}\n${meta.artist ?: ""}"
            else -> "Ready"
        }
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

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        setOnClickListener { onClick() }
    }
}
