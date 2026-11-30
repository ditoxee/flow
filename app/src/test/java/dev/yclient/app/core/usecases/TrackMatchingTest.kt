package dev.yclient.app.core.usecases

import dev.yclient.app.core.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatchingTest {
    private fun track(id: String, title: String, artist: String) = Track(id, title, listOf(artist), "", 0L, null)

    @Test
    fun matchesWordsInAnyOrderIgnoringCaseAndYo() {
        val song = track("1", "Ёлка", "Мумий Тролль")
        assertTrue(TrackMatching.matches(song, "тролль елка"))
        assertTrue(TrackMatching.matches(song, "  "))
        assertFalse(TrackMatching.matches(song, "сплин"))
    }

    @Test
    fun exactTitleRisesKeepingServiceOrderOtherwise() {
        val cover = track("1", "Believer (Cover)", "Someone")
        val remix = track("2", "Believer Remix", "DJ")
        val original = track("3", "Believer", "Imagine Dragons")
        val other = track("4", "Thunder", "Imagine Dragons")
        val ranked = TrackMatching.rank("believer", listOf(other, cover, remix, original))
        assertEquals(listOf("3", "1", "2", "4"), ranked.map { it.id })
    }
}
