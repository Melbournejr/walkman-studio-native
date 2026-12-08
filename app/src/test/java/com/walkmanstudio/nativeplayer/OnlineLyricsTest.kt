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
    }
    @Test fun boundsResultCount() {
        val json = "[" + List(50) { "{\"trackName\":\"T\"}" }.joinToString(",") + "]"
        assertEquals(30, OnlineLyrics.parse(json).size)
    }
}
