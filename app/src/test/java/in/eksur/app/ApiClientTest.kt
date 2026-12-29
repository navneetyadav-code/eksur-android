package `in`.eksur.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiClientTest {

    @Test
    fun `search response parses into songs`() {
        val body = """
            {"tracks":[
              {"id":"abc","videoId":"abc","name":"Gehra Hua",
               "artists":[{"name":"Shashwat Sachdev"}],
               "image":"https://example.com/a.jpg","source":"youtube"},
              {"id":"","videoId":"","name":"","artists":[],"image":""}
            ]}
        """.trimIndent()
        val songs = ApiClient.parseSearch(body)
        assertEquals(1, songs.size)
        assertEquals("Gehra Hua", songs[0].title)
        assertEquals("Shashwat Sachdev", songs[0].artist)
    }

    @Test
    fun `empty search response is empty list not crash`() {
        assertTrue(ApiClient.parseSearch("{}").isEmpty())
        assertTrue(ApiClient.parseSearch("""{"tracks":[]}""").isEmpty())
    }

    @Test
    fun `resolve relative audio url becomes absolute`() {
        val url = ApiClient.parseResolve(
            """{"source":"jiosaavn","audioUrl":"/api/audio/abc"}""",
            "https://blu3.example.com"
        )
        assertEquals("https://blu3.example.com/api/audio/abc", url)
    }

    @Test
    fun `resolve without audio url is null`() {
        assertNull(ApiClient.parseResolve("""{"error":"not found"}""", "https://x"))
    }
}
