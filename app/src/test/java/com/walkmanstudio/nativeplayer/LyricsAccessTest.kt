// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.walkmanstudio.nativeplayer.library.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsAccessTest {
    @get:Rule val compose = createComposeRule()
    private val track = TrackEntity(id = 91, rootId = "lyrics-test", documentId = "test-track", uri = "content://test",
        parentId = null, name = "song.mp3", relativePath = "song.mp3", mimeType = "audio/mpeg", size = 1,
        lastModified = 1, naturalSortKey = "song", generation = 1, title = "Song", artist = "Artist", album = "Album")

    @Test fun lyricsAreShownFirstAndSearchFieldsAreReachable() {
        compose.setContent {
            MaterialTheme {
                LyricsDialog(track, searchTracks = { _, _ -> listOf(LyricsMatch("Song", "Artist", "Album", "The words")) }) {}
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("The words").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("The words").assertIsDisplayed()
        compose.onNodeWithText("Tìm lại hoặc sửa tên, ca sĩ, album").performClick()
        compose.onNodeWithText("Tên bài hát", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Ca sĩ", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Tìm kiếm").assertExists()
    }

    @Test fun synchronizedLyricsTrackPlaybackAndSeek() {
        val position = androidx.compose.runtime.mutableLongStateOf(1500L)
        compose.setContent {
            MaterialTheme {
                LyricsDialog(track.copy(documentId = "sync-test"), positionMs = position.longValue,
                    searchTracks = { _, _ -> listOf(LyricsMatch("Song", "Artist", "Album", "First\nSecond",
                        "[00:01.00] First\n[00:05.00] Second")) }) {}
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("First").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("First", useUnmergedTree = true).assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Câu đang hát"))
        compose.runOnIdle { position.longValue = 6000L }
        compose.onNodeWithText("Second", useUnmergedTree = true).assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Câu đang hát"))
    }

    @Test fun studioCassetteAndVinylExposeLyricsAction() {
        var pressed = 0
        var mode = androidx.compose.runtime.mutableStateOf(NowPlayingMode.CASSETTE)
        compose.setContent {
            MaterialTheme {
                CassettePlayerScreen(WalkmanTheme.MIO, CassetteScreenState(title = "Song", trackId = "91"),
                    CassetteActions(lyrics = { pressed++ }), mode = mode.value)
            }
        }
        compose.onNodeWithContentDescription("Lời bài hát và thông tin").assertIsDisplayed().performClick()
        compose.runOnIdle { mode.value = NowPlayingMode.VINYL }
        compose.onNodeWithContentDescription("Lời bài hát và thông tin").assertIsDisplayed().performClick()
        assertEquals(2, pressed)
    }
}
