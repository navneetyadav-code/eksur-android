package `in`.eksur.core

/** Shared domain models. Pure Kotlin: no Android, no UI, no network. */
data class Track(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String = "",
    val durationMs: Long = 0,
    val artworkUrl: String? = null,
    val language: String? = null,
    val genre: String? = null,
    val era: String? = null,
) {
    val primaryArtist: String get() = artists.firstOrNull().orEmpty()
}

enum class Signal { PLAY, COMPLETE, LIKE, REPEAT, EARLY_SKIP, SKIP, SEARCH }

data class TasteProfile(
    val artistScores: Map<String, Double> = emptyMap(),
    val trackScores: Map<String, Double> = emptyMap(),
    val languageScores: Map<String, Double> = emptyMap(),
    val genreScores: Map<String, Double> = emptyMap(),
    val eraScores: Map<String, Double> = emptyMap(),
    val heardAtMs: Map<String, Long> = emptyMap(),
    val suppressedArtists: Set<String> = emptySet(),
)
