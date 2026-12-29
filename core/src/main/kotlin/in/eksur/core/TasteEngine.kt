package `in`.eksur.core

import kotlin.math.max

/**
 * EkSur taste engine — Kotlin port of the web taste v2 logic.
 * Implicit feedback only: like/complete/repeat boost hard, early skip
 * suppresses the track and, repeated, the artist. Ranking reserves a
 * slice for novelty (exploration) and never repeats a track heard in
 * the same session. Pure functions so web/app behaviour cannot drift
 * in the rules, only in presentation.
 */
object TasteEngine {
    const val EXPLORATION_RATE = 0.15
    private const val SESSION_COOLDOWN_MS = 6 * 60 * 60 * 1000L

    fun record(profile: TasteProfile, signal: Signal, track: Track, nowMs: Long): TasteProfile {
        val weight = when (signal) {
            Signal.LIKE -> 3.0
            Signal.COMPLETE -> 2.0
            Signal.REPEAT -> 2.5
            Signal.PLAY -> 0.5
            Signal.SEARCH -> 0.3
            Signal.SKIP -> -0.8
            Signal.EARLY_SKIP -> -2.0
        }
        fun bump(map: Map<String, Double>, key: String?, factor: Double = 1.0) =
            if (key.isNullOrBlank()) map else map + (key to (map[key] ?: 0.0) + weight * factor)

        val artistScore = (profile.artistScores[track.primaryArtist] ?: 0.0) + weight
        val suppressed = if (artistScore <= -6.0) {
            profile.suppressedArtists + track.primaryArtist
        } else {
            profile.suppressedArtists - track.primaryArtist
        }
        return profile.copy(
            artistScores = bump(profile.artistScores, track.primaryArtist),
            trackScores = bump(profile.trackScores, track.id),
            languageScores = bump(profile.languageScores, track.language, 0.6),
            genreScores = bump(profile.genreScores, track.genre, 0.6),
            eraScores = bump(profile.eraScores, track.era, 0.4),
            heardAtMs = if (signal == Signal.PLAY || signal == Signal.COMPLETE) {
                profile.heardAtMs + (track.id to nowMs)
            } else profile.heardAtMs,
            suppressedArtists = suppressed,
        )
    }

    fun score(profile: TasteProfile, track: Track): Double {
        if (track.primaryArtist in profile.suppressedArtists) return Double.NEGATIVE_INFINITY
        return (profile.artistScores[track.primaryArtist] ?: 0.0) * 2.0 +
            (profile.trackScores[track.id] ?: 0.0) +
            (profile.languageScores[track.language] ?: 0.0) +
            (profile.genreScores[track.genre] ?: 0.0) +
            (profile.eraScores[track.era] ?: 0.0) * 0.5
    }

    /**
     * Rank candidates for Up Next (recommendations only, no user queue).
     * Anti-repeat: tracks heard within the session cooldown are excluded
     * unless that would empty the list. Exploration: every ~7th slot is
     * filled from the tail so the feed does not collapse to one artist.
     */
    fun rank(
        profile: TasteProfile,
        candidates: List<Track>,
        nowMs: Long,
        limit: Int = 30,
    ): List<Track> {
        val fresh = candidates.filter {
            val heard = profile.heardAtMs[it.id] ?: return@filter true
            nowMs - heard > SESSION_COOLDOWN_MS
        }
        val pool = (fresh.ifEmpty { candidates })
            .distinctBy { it.id }
            .sortedByDescending { score(profile, it) }
            .filter { score(profile, it) != Double.NEGATIVE_INFINITY }
        if (pool.size <= 3) return pool.take(limit)

        val exploreEvery = max(2, (1.0 / EXPLORATION_RATE).toInt())
        val result = mutableListOf<Track>()
        val tail = pool.drop(pool.size / 2).toMutableList()
        var i = 0
        for (track in pool) {
            if (result.size >= limit) break
            if (i > 0 && i % exploreEvery == 0 && tail.isNotEmpty()) {
                val pick = tail.removeAt(0)
                if (pick !in result) result += pick
            }
            if (track !in result && result.size < limit) result += track
            i++
        }
        return result.take(limit)
    }
}
