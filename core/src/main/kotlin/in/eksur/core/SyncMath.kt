package `in`.eksur.core

/**
 * Room playback sync math, shared by every client.
 * Host publishes (positionMs, hostClockMs, playing); guests estimate
 * the current position with their clock offset and correct drift
 * gently: seek only when drift is large, nudge rate when small.
 */
object SyncMath {
    const val SEEK_THRESHOLD_MS = 750L
    const val IGNORE_THRESHOLD_MS = 120L

    fun estimatedPosition(
        hostPositionMs: Long,
        hostClockMs: Long,
        guestClockMs: Long,
        clockOffsetMs: Long,
        playing: Boolean,
        durationMs: Long,
    ): Long {
        if (!playing) return hostPositionMs.coerceIn(0, durationMs)
        val elapsed = (guestClockMs + clockOffsetMs) - hostClockMs
        return (hostPositionMs + elapsed).coerceIn(0, durationMs)
    }

    /** Clock offset from a ping round trip: serverTime - midpoint. */
    fun clockOffset(clientSendMs: Long, serverMs: Long, clientReceiveMs: Long): Long =
        serverMs - (clientSendMs + clientReceiveMs) / 2

    enum class Correction { NONE, NUDGE_FASTER, NUDGE_SLOWER, SEEK }

    fun correction(localPositionMs: Long, targetPositionMs: Long): Correction {
        val drift = targetPositionMs - localPositionMs
        return when {
            kotlin.math.abs(drift) <= IGNORE_THRESHOLD_MS -> Correction.NONE
            kotlin.math.abs(drift) > SEEK_THRESHOLD_MS -> Correction.SEEK
            drift > 0 -> Correction.NUDGE_FASTER
            else -> Correction.NUDGE_SLOWER
        }
    }
}
