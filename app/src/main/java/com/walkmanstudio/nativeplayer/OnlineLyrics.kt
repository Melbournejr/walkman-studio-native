// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
internal fun LyricsDialog(track: TrackEntity, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember(track.id) { mutableStateOf(track.title.orEmpty().ifBlank { track.name }) }
    var artist by remember(track.id) { mutableStateOf(track.artist.orEmpty()) }
    var album by remember(track.id) { mutableStateOf(track.album.orEmpty()) }
    var results by remember(track.id) { mutableStateOf<List<LyricsMatch>>(emptyList()) }
    var selected by remember(track.id) { mutableStateOf(UserMetadata.lyrics(context, track)?.let { LyricsMatch(title, artist, album, it) }) }
    var busy by remember(track.id) { mutableStateOf(false) }
    var message by remember(track.id) { mutableStateOf("") }
    fun search() {
        if (busy) return
        scope.launch {
            busy = true; message = "Đang tìm trên LRCLIB…"
            try {
                results = OnlineLyrics.search(title, artist)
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
                message = if (results.isEmpty()) "Không tìm thấy. Thử sửa tên bài hoặc ca sĩ." else if (selected != null) "Đã tìm thấy lời; có thể chọn bản thu khác bên dưới." else "Chọn đúng bản thu bên dưới."
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (error: Exception) { results = emptyList(); message = "Không thể tìm: ${error.message ?: "lỗi mạng"}" }
            finally { busy = false }
        }
    }
    LaunchedEffect(track.id) { search() }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Lời bài hát và thông tin") }, text = {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Tìm trên LRCLIB: tên bài hát và ca sĩ sẽ được gửi tới dịch vụ.", style = MaterialTheme.typography.bodySmall) }
            item { OutlinedTextField(title, { title = it }, label = { Text("Tên bài hát") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(artist, { artist = it }, label = { Text("Ca sĩ") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(album, { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { Row { TextButton(onClick = ::search, enabled = !busy && title.isNotBlank()) { Text("Tìm kiếm") }
                TextButton(onClick = {
                    val cleanTitle = title.trim(); val cleanArtist = artist.trim(); val cleanAlbum = album.trim()
                    if (cleanTitle.isNotEmpty()) scope.launch {
                        UserMetadata.save(context, track, cleanTitle, cleanArtist, cleanAlbum)
                        LibraryDatabase.getInstance(context.applicationContext).libraryDao().updateUserMetadata(track.id, cleanTitle, cleanArtist, cleanAlbum)
                        message = "Đã lưu thông tin trong ứng dụng; không sửa tệp nhạc."
                    }
                }, enabled = title.isNotBlank()) { Text("Lưu thông tin") } } }
            item { Text(message, style = MaterialTheme.typography.bodySmall) }
            selected?.let { match -> item { HorizontalDivider(); Text(match.lyrics.ifBlank { "Bản này chưa có lời bài hát." }) } }
            items(results) { match ->
                TextButton(onClick = { selected = match; title = match.title; artist = match.artist; album = match.album; UserMetadata.saveLyrics(context, track, match.lyrics) }) {
                    Text("${match.title} — ${match.artist}\n${match.album}")
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Đóng") } })
}
