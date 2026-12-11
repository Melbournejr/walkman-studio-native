// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer.library

import android.content.Context
import java.security.MessageDigest

/** Overrides belong to the application, never to the source audio file. */
object UserMetadata {
    private fun key(track: TrackEntity): String = MessageDigest.getInstance("SHA-256")
        .digest((track.rootId + "\u0000" + track.documentId).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    private fun prefs(context: Context) = context.getSharedPreferences("user_metadata", Context.MODE_PRIVATE)
    fun title(context: Context, track: TrackEntity): String? = prefs(context).getString(key(track) + ".title", null)
    fun artist(context: Context, track: TrackEntity): String? = prefs(context).getString(key(track) + ".artist", null)
    fun album(context: Context, track: TrackEntity): String? = prefs(context).getString(key(track) + ".album", null)
    fun lyrics(context: Context, track: TrackEntity): String? = prefs(context).getString(key(track) + ".lyrics", null)
    fun syncedLyrics(context: Context, track: TrackEntity): String? = prefs(context).getString(key(track) + ".syncedLyrics", null)
    fun saveLyrics(context: Context, track: TrackEntity, lyrics: String, synced: String = "") {
        val prefix = key(track)
        val editor = prefs(context).edit()
        if (lyrics.isBlank()) editor.remove(prefix + ".lyrics") else editor.putString(prefix + ".lyrics", lyrics)
        if (synced.isBlank()) editor.remove(prefix + ".syncedLyrics") else editor.putString(prefix + ".syncedLyrics", synced)
        editor.apply()
    }
    fun save(context: Context, track: TrackEntity, title: String, artist: String, album: String) {
        val prefix = key(track)
        prefs(context).edit().putString("$prefix.title", title).putString("$prefix.artist", artist)
            .putString("$prefix.album", album).apply()
    }
}
