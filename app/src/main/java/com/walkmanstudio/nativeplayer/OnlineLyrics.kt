// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.walkmanstudio.nativeplayer.library.LibraryDatabase
import com.walkmanstudio.nativeplayer.library.TrackEntity
import com.walkmanstudio.nativeplayer.library.UserMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

internal data class LyricsMatch(val title: String, val artist: String, val album: String, val lyrics: String)

/** LRCLIB is queried only after opening the lyrics screen or explicitly searching. */
internal object OnlineLyrics {
    suspend fun search(title: String, artist: String): List<LyricsMatch> = withContext(Dispatchers.IO) {
        require(title.isNotBlank()) { "Nhập tên bài hát" }
        val uri = Uri.parse("https://lrclib.net/api/search").buildUpon()
            .appendQueryParameter("track_name", title.trim()).apply {
                if (artist.isNotBlank()) appendQueryParameter("artist_name", artist.trim())
            }.build()
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "MioPlayer/1.5 (Android music player)")
            val status = connection.responseCode
            check(status == 200) { "Dịch vụ trả về HTTP $status" }
            val bytes = connection.inputStream.use { it.readBytesLimited(1_000_000) }
            parse(bytes.toString(Charsets.UTF_8))
        } finally { connection.disconnect() }
    }
    internal fun parse(body: String): List<LyricsMatch> {
            val json = JSONArray(body)
            return (0 until minOf(json.length(), 30)).mapNotNull { index ->
                val row = json.optJSONObject(index) ?: return@mapNotNull null
                val plain = row.optString("plainLyrics", "").takeUnless { it == "null" }.orEmpty()
                val synced = row.optString("syncedLyrics", "").takeUnless { it == "null" }.orEmpty()
                LyricsMatch(row.optString("trackName"), row.optString("artistName"), row.optString("albumName"),
                    plain.ifBlank { synced.replace(Regex("(?m)^\\[[0-9:.]+]\\s*"), "") })
            }
    }
    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            check(out.size() + count <= limit) { "Phản hồi quá lớn" }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}

@Composable
internal fun LyricsDialog(track: TrackEntity,
    searchTracks: suspend (String, String) -> List<LyricsMatch> = OnlineLyrics::search,
    dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(track.id) { mutableStateOf(track.title.orEmpty().ifBlank { track.name }) }
    var artist by remember(track.id) { mutableStateOf(track.artist.orEmpty()) }
    var album by remember(track.id) { mutableStateOf(track.album.orEmpty()) }
    var results by remember(track.id) { mutableStateOf<List<LyricsMatch>>(emptyList()) }
    var selected by remember(track.id) { mutableStateOf(UserMetadata.lyrics(context, track)?.let { LyricsMatch(title, artist, album, it) }) }
    var editing by remember(track.id) { mutableStateOf(false) }
    var busy by remember(track.id) { mutableStateOf(false) }
    var message by remember(track.id) { mutableStateOf("") }
    fun search() {
        if (busy) return
        scope.launch {
            busy = true; message = "Đang tìm trên LRCLIB…"
            try {
                results = searchTracks(title, artist)
                val exactCandidates = results.filter { match ->
                    match.title.trim().equals(title.trim(), ignoreCase = true) &&
                        artist.isNotBlank() && match.artist.trim().equals(artist.trim(), ignoreCase = true) && match.lyrics.isNotBlank()
                }
                val albumMatches = exactCandidates.filter { album.isNotBlank() && it.album.trim().equals(album.trim(), ignoreCase = true) }
                val exact = (if (albumMatches.isNotEmpty()) albumMatches else exactCandidates).singleOrNull()
                if (exact != null) {
                    selected = exact
                    UserMetadata.saveLyrics(context, track, exact.lyrics)
                }
                message = if (results.isEmpty()) "Không tìm thấy. Thử sửa tên bài hoặc ca sĩ." else if (selected != null) "Đã tìm thấy lời; có thể chọn bản thu khác bên dưới." else "Nhấn Tìm lại hoặc sửa để chọn đúng bản thu."
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (error: Exception) { results = emptyList(); message = "Không thể tìm: ${error.message ?: "lỗi mạng"}" }
            finally { busy = false }
        }
    }
    LaunchedEffect(track.id) { search() }
    BackHandler(onBack = dismiss)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .55f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}.padding(20.dp),
        contentAlignment = Alignment.Center) {
      Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 6.dp,
          modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).fillMaxHeight(.85f)) {
       Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Lời bài hát và thông tin", style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth()) {
                Text(if (editing) "← Xem lời bài hát" else "Tìm lại hoặc sửa tên, ca sĩ, album")
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
            if (!editing) {
                Text(selected?.lyrics?.takeIf(String::isNotBlank)
                    ?: if (busy) "Đang tìm lời bài hát…" else "Chưa có lời. Nhấn Tìm lại hoặc sửa để chọn bản thu.")
            } else {
                Text("Tìm trên LRCLIB: tên bài hát và ca sĩ sẽ được gửi tới dịch vụ.", style = MaterialTheme.typography.bodySmall)
                MetadataField("Tên bài hát", title) { title = it }
                MetadataField("Ca sĩ", artist) { artist = it }
                MetadataField("Album", album) { album = it }
                Row {
                    TextButton(onClick = ::search, enabled = !busy && title.isNotBlank()) { Text("Tìm kiếm") }
                    TextButton(onClick = {
                        val cleanTitle = title.trim(); val cleanArtist = artist.trim(); val cleanAlbum = album.trim()
                        if (cleanTitle.isNotEmpty()) scope.launch {
                            UserMetadata.save(context, track, cleanTitle, cleanArtist, cleanAlbum)
                            LibraryDatabase.getInstance(context.applicationContext).libraryDao().updateUserMetadata(track.id, cleanTitle, cleanArtist, cleanAlbum)
                            message = "Đã lưu thông tin trong ứng dụng; không sửa tệp nhạc."
                        }
                    }, enabled = title.isNotBlank()) { Text("Lưu thông tin") }
                }
                results.forEach { match ->
                    TextButton(onClick = {
                        selected = match; title = match.title; artist = match.artist; album = match.album
                        UserMetadata.saveLyrics(context, track, match.lyrics)
                        editing = false
                    }) { Text("${match.title} — ${match.artist}\n${match.album}") }
                }
            }
        }
        TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) { Text("Đóng") }
       }
      }
    }
}

@Composable
private fun MetadataField(label: String, value: String, change: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(value = value, onValueChange = change, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = label }
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp))
    }
}
