package `in`.eksur.core

/**
 * Recommendation query planning: which searches to run to fill
 * Up Next / home shelves. Ported from the web recommendations logic.
 * The client executes queries against the server search API, then
 * ranks results with TasteEngine. Queries are data, not UI.
 */
object Recommendations {

    fun queriesFor(profile: TasteProfile, seed: Track?, hourOfDay: Int): List<String> {
        val queries = mutableListOf<String>()
        seed?.let {
            queries += "${it.primaryArtist} best songs"
            it.genre?.let { genre -> queries += "$genre hits" }
            it.language?.let { language -> queries += "$language romantic songs" }
        }
        profile.artistScores.entries
            .sortedByDescending { it.value }
            .take(3)
            .forEach { queries += "${it.key} songs" }
        profile.languageScores.entries
            .maxByOrNull { it.value }
            ?.let { queries += "${it.key} trending songs" }
        queries += moodQuery(hourOfDay)
        queries += "trending songs"
        return queries.distinct().take(6)
    }

    fun moodQuery(hourOfDay: Int): String = when (hourOfDay) {
        in 5..10 -> "morning fresh songs"
        in 11..16 -> "feel good songs"
        in 17..21 -> "evening romantic songs"
        else -> "late night lofi songs"
    }

    /** Home shelves in display order; ranking personalises within each. */
    fun shelves(profile: TasteProfile): List<String> {
        val shelves = mutableListOf("Made for you", "Trending now")
        profile.languageScores.entries.maxByOrNull { it.value }
            ?.let { shelves += "Best of ${it.key}" }
        shelves += listOf("Romantic", "Party", "Lo-fi", "Discover")
        return shelves.distinct()
    }
}
