// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.walkmanstudio.nativeplayer.library.TrackEntity
import org.junit.Assert.assertEquals
import com.walkmanstudio.nativeplayer.library.UserMetadata
import org.robolectric.RuntimeEnvironment
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        compose.onNodeWithContentDescription("Hiện lời bài hát").assertIsDisplayed().performClick()
        compose.runOnIdle { mode.value = NowPlayingMode.VINYL }
        compose.onNodeWithContentDescription("Hiện lời bài hát").assertIsDisplayed().performClick()
        assertEquals(2, pressed)
    }

    @Test fun inlineTimedLyricsScrollAfterPlaybackAndSeekInBothDirections() {
        var position by mutableLongStateOf(1500L)
        val lrc = (1..45).joinToString("\n") { "[00:${it.toString().padStart(2, '0')}.00] Dòng thử $it" }
        compose.setContent { MaterialTheme {
            InlineLyrics("", lrc, position, Modifier.size(300.dp, 180.dp))
        } }
        val active = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Câu đang hát")
        compose.onNodeWithText("Dòng thử 1").assert(active).assertIsDisplayed()
        compose.runOnIdle { position = 35000L }
        compose.onNodeWithText("Dòng thử 35").assert(active).assertIsDisplayed()
        compose.runOnIdle { position = 5000L }
        compose.onNodeWithText("Dòng thử 5").assert(active).assertIsDisplayed()
        compose.runOnIdle { position = 0L }
        compose.onNodeWithText("Dòng thử 1").assertIsDisplayed()
        compose.onAllNodes(active).assertCountEquals(0)
    }

    @Test fun plainLyricsAllowManualScrollWithoutFollowingTheClock() {
        var position by mutableLongStateOf(0L)
        val plain = (1..50).joinToString("\n") { "Dòng thường $it" }
        compose.setContent { MaterialTheme {
            InlineLyrics(plain, "", position, Modifier.size(300.dp, 180.dp))
        } }
        compose.onNodeWithTag("inline-lyrics-lines").performScrollToNode(hasText("Dòng thường 50"))
        compose.onNodeWithText("Dòng thường 50").assertIsDisplayed()
        compose.runOnIdle { position = 60000L }
        compose.onNodeWithText("Dòng thường 50").assertIsDisplayed()
    }

    @Test fun inlineLyricsReuseCacheObserveEditorAndClearWhenTrackChanges() {
        val context = RuntimeEnvironment.getApplication()
        val cachedTrack = track.copy(documentId = "inline-cache")
        UserMetadata.saveLyrics(context, cachedTrack, "Lời trong bộ nhớ")
        var current by mutableStateOf(cachedTrack)
        var searches = 0
        compose.setContent { MaterialTheme {
            NowPlayingLyrics(current, 0, Modifier.size(300.dp, 320.dp),
                searchTracks = { _, _ -> searches++; emptyList() }, edit = {})
        } }
        compose.onNodeWithText("Lời trong bộ nhớ").assertIsDisplayed()
        assertEquals(0, searches)
        compose.runOnIdle { UserMetadata.saveLyrics(context, cachedTrack, "Lời vừa chọn") }
        compose.onNodeWithText("Lời vừa chọn").assertIsDisplayed()
        compose.runOnIdle { current = track.copy(id = 92, documentId = "inline-empty") }
        compose.onNodeWithText("Lời vừa chọn").assertDoesNotExist()
        compose.onNodeWithText("Chưa có lời bài hát.").assertIsDisplayed()
        assertEquals(1, searches)
    }

    @Test fun inlineLookupReusesExistingMatchingAndStoresSynchronizedLyrics() {
        val context = RuntimeEnvironment.getApplication()
        val uncached = track.copy(documentId = "inline-lookup")
        val synced = "[00:01.00] Dòng đồng bộ thử"
        compose.setContent { MaterialTheme {
            NowPlayingLyrics(uncached, 1500, Modifier.size(300.dp, 320.dp),
                searchTracks = { _, _ -> listOf(LyricsMatch("Song", "Artist", "Album", "Dòng đồng bộ thử", synced)) }, edit = {})
        } }
        compose.onNodeWithText("Dòng đồng bộ thử").assertIsDisplayed()
        assertEquals(synced, UserMetadata.syncedLyrics(context, uncached))
    }

    @Test fun lyricToggleReplacesArtworkWithoutMovingTransportAcrossDisplays() {
        var mode by mutableStateOf(NowPlayingMode.CLASSIC)
        var show by mutableStateOf(false)
        compose.setContent { StudioTheme("dark") {
            val action = CassetteActions(lyrics = { show = !show }, lyricsVisible = show)
            val content: (@Composable (Modifier) -> Unit)? = if (show) {
                { modifier -> InlineLyrics("Lời hiện trong trình phát", "", 0, modifier) }
            } else null
            Column(Modifier.size(390.dp, 800.dp)) {
                if (mode == NowPlayingMode.CLASSIC) {
                    LyricsToggleButton(true, show, action.lyrics)
                    MioNowPlaying(PlaybackUi(id = "91", title = "Song"), emptyList(), action, lyricContent = content) {}
                } else CassettePlayerScreen(WalkmanTheme.MIO, CassetteScreenState(title = "Song", trackId = "91"),
                    action, mode = mode, lyricContent = content)
            }
        } }
        for (display in listOf(NowPlayingMode.CLASSIC, NowPlayingMode.CASSETTE, NowPlayingMode.VINYL)) {
            compose.runOnIdle { mode = display; show = false }
            val before = compose.onNodeWithContentDescription("Phát").fetchSemanticsNode().boundsInRoot
            compose.onNodeWithContentDescription("Hiện lời bài hát").performClick()
            compose.onNodeWithText("Lời hiện trong trình phát").assertIsDisplayed()
            assertEquals(before, compose.onNodeWithContentDescription("Phát").fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithContentDescription("Ẩn lời bài hát").performClick()
            compose.onNodeWithText("Lời hiện trong trình phát").assertDoesNotExist()
        }
    }
}
