package `in`.eksur.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoreTest {
    private fun track(id: String, artist: String) =
        Track(id = id, title = "Song $id", artists = listOf(artist), language = "Hindi")

    @Test
    fun `liked artist ranks above unknown artist`() {
        var profile = TasteProfile()
        profile = TasteEngine.record(profile, Signal.LIKE, track("1", "Arijit"), 0)
        val ranked = TasteEngine.rank(
            profile, listOf(track("2", "Unknown"), track("3", "Arijit")), nowMs = 10_000
        )
        assertEquals("3", ranked.first().id)
    }

    @Test
    fun `repeated early skips suppress the artist`() {
        var profile = TasteProfile()
        repeat(4) {
            profile = TasteEngine.record(profile, Signal.EARLY_SKIP, track("x$it", "Bad"), 0)
        }
        val ranked = TasteEngine.rank(
            profile, listOf(track("a", "Bad"), track("b", "Good")), nowMs = 10_000
        )
        assertTrue(ranked.none { it.primaryArtist == "Bad" })
    }

    @Test
    fun `track heard this session is not repeated`() {
        var profile = TasteProfile()
        profile = TasteEngine.record(profile, Signal.PLAY, track("1", "A"), nowMs = 1_000)
        val ranked = TasteEngine.rank(
            profile, listOf(track("1", "A"), track("2", "B")), nowMs = 2_000
        )
        assertEquals(listOf("2"), ranked.map { it.id })
    }

    @Test
    fun `sync position advances while playing and freezes when paused`() {
        assertEquals(
            15_000L,
            SyncMath.estimatedPosition(10_000, 100_000, 105_000, 0, true, 300_000)
        )
        assertEquals(
            10_000L,
            SyncMath.estimatedPosition(10_000, 100_000, 105_000, 0, false, 300_000)
        )
    }

    @Test
    fun `drift correction thresholds`() {
        assertEquals(SyncMath.Correction.NONE, SyncMath.correction(10_000, 10_050))
        assertEquals(SyncMath.Correction.NUDGE_FASTER, SyncMath.correction(10_000, 10_400))
        assertEquals(SyncMath.Correction.SEEK, SyncMath.correction(10_000, 12_000))
    }

    @Test
    fun `clock offset uses round trip midpoint`() {
        assertEquals(500L, SyncMath.clockOffset(1_000, 2_000, 2_000))
    }

    @Test
    fun `taste profile survives encode decode round trip`() {
        var profile = TasteProfile()
        profile = TasteEngine.record(profile, Signal.LIKE, track("1", "Arijit"), 100)
        profile = TasteEngine.record(profile, Signal.PLAY, track("2", "Shreya"), 200)
        val restored = TasteStore.decode(TasteStore.encode(profile))
        assertEquals(profile.artistScores, restored.artistScores)
        assertEquals(profile.heardAtMs, restored.heardAtMs)
    }

    @Test
    fun `merge keeps stronger signal`() {
        val a = TasteProfile(artistScores = mapOf("A" to 1.0))
        val b = TasteProfile(artistScores = mapOf("A" to -4.0, "B" to 2.0))
        val merged = TasteStore.merge(a, b)
        assertEquals(-4.0, merged.artistScores["A"])
        assertEquals(2.0, merged.artistScores["B"])
    }

    @Test
    fun `recommendation queries use seed and taste`() {
        var profile = TasteProfile()
        profile = TasteEngine.record(profile, Signal.LIKE, track("1", "Arijit"), 0)
        val queries = Recommendations.queriesFor(profile, track("9", "Shreya"), hourOfDay = 20)
        assertTrue(queries.any { it.contains("Shreya") })
        assertTrue(queries.any { it.contains("Arijit") })
        assertTrue(queries.size <= 6)
    }
}
