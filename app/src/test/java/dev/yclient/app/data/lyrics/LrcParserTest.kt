package dev.yclient.app.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun syncedLinesAreSortedAndRepeatedTagsExpanded() {
        val lyrics = LrcParser.parse("[ar:Imagine Dragons]\n[00:12.15] I'm fired up\n[00:05.5][01:00.123] Believer\n\n")!!
        assertTrue(lyrics.isSynced)
        assertEquals(listOf(5_500L, 12_150L, 60_123L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("Believer", "I'm fired up", "Believer"), lyrics.lines.map { it.text })
    }

    @Test
    fun plainTextIsNotSynced() {
        val lyrics = LrcParser.parse("First line\nSecond line")!!
        assertFalse(lyrics.isSynced)
        assertEquals(2, lyrics.lines.size)
        assertEquals(-1, lyrics.lineAt(10_000L))
    }

    @Test
    fun currentLineFollowsPosition() {
        val lyrics = LrcParser.parse("[00:01.00] a\n[00:03.00] b\n[00:05.00] c")!!
        assertEquals(-1, lyrics.lineAt(500L))
        assertEquals(0, lyrics.lineAt(1_000L))
        assertEquals(1, lyrics.lineAt(4_999L))
        assertEquals(2, lyrics.lineAt(99_000L))
    }

    @Test
    fun emptyTextGivesNull() {
        assertNull(LrcParser.parse("  \n[ti:x]\n"))
    }
}
