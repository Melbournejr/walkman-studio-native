// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@org.robolectric.annotation.Config(application = android.app.Application::class)
@RunWith(RobolectricTestRunner::class)
class OnlineLyricsTest {
    @Test fun parsesPlainAndSynchronizedLyrics() {
        val matches = OnlineLyrics.parse("""[
          {"trackName":"Bài hát", "artistName":"Ca sĩ", "albumName":"Album", "plainLyrics":"Dòng một\nDòng hai", "syncedLyrics":null},
          {"trackName":"Khác", "artistName":"Ca sĩ", "albumName":"", "plainLyrics":null, "syncedLyrics":"[00:01.00] Một\n[00:02.00] Hai"}
        ]""")
        assertEquals("Bài hát", matches[0].title)
        assertEquals("Dòng một\nDòng hai", matches[0].lyrics)
        assertEquals("Một\nHai", matches[1].lyrics)
        assertEquals("[00:01.00] Một\n[00:02.00] Hai", matches[1].syncedLyrics)
    }
    @Test fun synchronizedLinesFollowTimeAndSeek() {
        val lines = LyricTiming.parse("[00:10.5] Second\n[00:01.25][00:03.125] First\n[00:99.00] Invalid\n[ar:Artist]")
        assertEquals(listOf(1250L, 3125L, 10500L), lines.map { it.timeMs })
        assertEquals(listOf("First", "First", "Second"), lines.map { it.text })
        assertEquals(-1, LyricTiming.activeIndex(lines, 1000))
        assertEquals(1, LyricTiming.activeIndex(lines, 5000))
        assertEquals(2, LyricTiming.activeIndex(lines, 11000))
        assertEquals(0, LyricTiming.activeIndex(lines, 1300))
    }
    @Test fun boundsResultCount() {
        val json = "[" + List(50) { "{\"trackName\":\"T\"}" }.joinToString(",") + "]"
        assertEquals(30, OnlineLyrics.parse(json).size)
    }
    @Test fun automaticSelectionRejectsAmbiguityAndPrefersTheAlbum() {
        val first = LyricsMatch("Song", "Artist", "One", "Fixture")
        val second = first.copy(album = "Two")
        assertEquals(null, selectLyricsMatch(listOf(first, second), "Song", "Artist", ""))
        assertEquals(second, selectLyricsMatch(listOf(first, second), "Song", "Artist", "Two"))
        assertEquals(null, selectLyricsMatch(listOf(first), "Song", "", "One"))
        assertEquals(null, selectLyricsMatch(listOf(first), "Other", "Artist", "One"))
    }
}
