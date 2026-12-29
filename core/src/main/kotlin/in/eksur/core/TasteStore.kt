package `in`.eksur.core

/**
 * Taste profile persistence format (shared contract).
 * Simple line-based encoding with no external dependency, so the same
 * profile can move between phone storage and the server /api/taste
 * sync without a JSON library in core. Versioned for future changes.
 */
object TasteStore {
    private const val HEADER = "eksur-taste-v1"

    fun encode(profile: TasteProfile): String = buildString {
        appendLine(HEADER)
        fun section(name: String, map: Map<String, Double>) {
            for ((k, v) in map.entries.sortedByDescending { it.value }.take(80)) {
                appendLine("$name\t${escape(k)}\t$v")
            }
        }
        section("artist", profile.artistScores)
        section("track", profile.trackScores)
        section("language", profile.languageScores)
        section("genre", profile.genreScores)
        section("era", profile.eraScores)
        for ((k, v) in profile.heardAtMs.entries.sortedByDescending { it.value }.take(250)) {
            appendLine("heard\t${escape(k)}\t$v")
        }
        for (artist in profile.suppressedArtists) {
            appendLine("suppressed\t${escape(artist)}")
        }
    }

    fun decode(text: String): TasteProfile {
        val lines = text.lines()
        if (lines.firstOrNull() != HEADER) return TasteProfile()
        val artists = mutableMapOf<String, Double>()
        val tracks = mutableMapOf<String, Double>()
        val languages = mutableMapOf<String, Double>()
        val genres = mutableMapOf<String, Double>()
        val eras = mutableMapOf<String, Double>()
        val heard = mutableMapOf<String, Long>()
        val suppressed = mutableSetOf<String>()
        for (line in lines.drop(1)) {
            val parts = line.split('\t')
            if (parts.size < 2) continue
            val key = unescape(parts[1])
            when (parts[0]) {
                "artist" -> parts.getOrNull(2)?.toDoubleOrNull()?.let { artists[key] = it }
                "track" -> parts.getOrNull(2)?.toDoubleOrNull()?.let { tracks[key] = it }
                "language" -> parts.getOrNull(2)?.toDoubleOrNull()?.let { languages[key] = it }
                "genre" -> parts.getOrNull(2)?.toDoubleOrNull()?.let { genres[key] = it }
                "era" -> parts.getOrNull(2)?.toDoubleOrNull()?.let { eras[key] = it }
                "heard" -> parts.getOrNull(2)?.toLongOrNull()?.let { heard[key] = it }
                "suppressed" -> suppressed += key
            }
        }
        return TasteProfile(artists, tracks, languages, genres, eras, heard, suppressed)
    }

    /** Merge local + server profile: stronger signal wins per key. */
    fun merge(a: TasteProfile, b: TasteProfile): TasteProfile {
        fun mergeMap(x: Map<String, Double>, y: Map<String, Double>): Map<String, Double> {
            val out = x.toMutableMap()
            for ((k, v) in y) {
                val current = out[k]
                if (current == null || kotlin.math.abs(v) > kotlin.math.abs(current)) out[k] = v
            }
            return out
        }
        val heard = (a.heardAtMs.keys + b.heardAtMs.keys).associateWith {
            maxOf(a.heardAtMs[it] ?: 0L, b.heardAtMs[it] ?: 0L)
        }
        return TasteProfile(
            artistScores = mergeMap(a.artistScores, b.artistScores),
            trackScores = mergeMap(a.trackScores, b.trackScores),
            languageScores = mergeMap(a.languageScores, b.languageScores),
            genreScores = mergeMap(a.genreScores, b.genreScores),
            eraScores = mergeMap(a.eraScores, b.eraScores),
            heardAtMs = heard,
            suppressedArtists = a.suppressedArtists + b.suppressedArtists,
        )
    }

    private fun escape(value: String) = value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unescape(value: String) = value.replace("\\n", "\n").replace("\\t", "\t").replace("\\\\", "\\")
}
