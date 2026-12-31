// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.walkmanstudio.nativeplayer.library.TrackEntity
import com.walkmanstudio.nativeplayer.library.UserMetadata
import kotlinx.coroutines.CancellationException

@Composable
internal fun LyricsToggleButton(enabled: Boolean, visible: Boolean, toggle: () -> Unit) {
    if (enabled) IconToggleButton(visible, { toggle() },
        colors = IconButtonDefaults.iconToggleButtonColors(checkedContentColor = MaterialTheme.colorScheme.primary)) {
        StudioIcon(R.drawable.ic_mio_note, if (visible) "Ẩn lời bài hát" else "Hiện lời bài hát")
    }
}

/** Reads the same cache and uses the same explicit lookup as the existing lyrics dialog. */
@Composable
internal fun NowPlayingLyrics(
    track: TrackEntity, positionMs: Long, modifier: Modifier = Modifier,
    searchTracks: suspend (String, String) -> List<LyricsMatch> = OnlineLyrics::search,
    edit: () -> Unit,
) {
    val context = LocalContext.current
    key(track.id, track.rootId, track.documentId) {
        fun cached(): LyricsMatch? {
            val plain = UserMetadata.lyrics(context, track).orEmpty()
            val synced = UserMetadata.syncedLyrics(context, track).orEmpty()
            return if (plain.isBlank() && LyricTiming.parse(synced).isEmpty()) null
                else LyricsMatch("", "", "", plain, synced)
        }
        var selected by remember { mutableStateOf(cached()) }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        DisposableEffect(context, track) {
            val preferences = context.getSharedPreferences("user_metadata", Context.MODE_PRIVATE)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> selected = cached() }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            selected = cached()
            onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        LaunchedEffect(track) {
            if (selected != null) return@LaunchedEffect
            busy = true
            try {
                val title = UserMetadata.title(context, track) ?: track.title.orEmpty().ifBlank { track.name }
                val artist = UserMetadata.artist(context, track) ?: track.artist.orEmpty()
                val album = UserMetadata.album(context, track) ?: track.album.orEmpty()
                val match = selectLyricsMatch(searchTracks(title, artist), title, artist, album)
                // The editor may have saved a choice while the lookup was in flight.
                selected = cached() ?: match?.also { UserMetadata.saveLyrics(context, track, it.lyrics, it.syncedLyrics) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
        Surface(modifier.testTag("now-playing-lyrics"), shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxSize().padding(MioSpacing.group)) {
                Text("Lời bài hát", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                val match = selected
                if (match != null) {
                    InlineLyrics(match.lyrics, match.syncedLyrics, positionMs, Modifier.weight(1f).fillMaxWidth())
                } else Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(if (busy) "Đang tìm lời bài hát…" else if (failed) "Không thể tải lời bài hát." else "Chưa có lời bài hát.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = edit) { Text("Tìm lại hoặc sửa") }
            }
        }
    }
}

@Composable
internal fun InlineLyrics(plain: String, synced: String, positionMs: Long, modifier: Modifier = Modifier) {
    val timed = remember(synced) { LyricTiming.parse(synced) }
    val lines = remember(plain, timed) { if (timed.isNotEmpty()) timed.map { it.text } else plain.lines() }
    val active = if (timed.isEmpty()) -1 else LyricTiming.activeIndex(timed, positionMs.coerceAtLeast(0))
    val list = rememberLazyListState()
    LaunchedEffect(active, timed) {
        if (timed.isNotEmpty()) list.animateScrollToItem(active.coerceAtLeast(0))
    }
    LazyColumn(modifier.testTag("inline-lyrics-lines"), state = list,
        contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(lines) { index, text ->
            val current = index == active
            Text(text, Modifier.fillMaxWidth().semantics { if (current) stateDescription = "Câu đang hát" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
