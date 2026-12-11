// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer.library

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserMetadataTest {
    @Test fun overridesFollowStableDocumentAndDoNotOverwriteAnotherTrack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val track = TrackEntity(rootId = "root", documentId = "track", uri = "content://track", parentId = null,
            name = "file.mp3", relativePath = "file.mp3", mimeType = "audio/mpeg", size = 1,
            lastModified = 1, naturalSortKey = "file", generation = 1)
        UserMetadata.save(context, track, "Tên đúng", "Ca sĩ", "Album")
        assertEquals("Tên đúng", UserMetadata.title(context, track.copy(id = 42, generation = 2)))
        assertEquals("Ca sĩ", UserMetadata.artist(context, track))
        assertEquals("Album", UserMetadata.album(context, track))
        UserMetadata.saveLyrics(context, track, "Lời đã chọn", "[00:01.00] Lời đã chọn")
        assertEquals("Lời đã chọn", UserMetadata.lyrics(context, track.copy(generation = 2)))
        assertEquals("[00:01.00] Lời đã chọn", UserMetadata.syncedLyrics(context, track))
        assertNull(UserMetadata.title(context, track.copy(documentId = "another")))
        assertNull(UserMetadata.lyrics(context, track.copy(documentId = "another")))
        UserMetadata.saveLyrics(context, track, "Không đồng bộ")
        assertNull(UserMetadata.syncedLyrics(context, track))
    }
}
