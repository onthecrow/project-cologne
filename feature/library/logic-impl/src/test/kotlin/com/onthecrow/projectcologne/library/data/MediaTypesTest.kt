package com.onthecrow.projectcologne.library.data

import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaTypesTest {

    @Test
    fun `the MIME type decides when it names audio or video`() {
        assertEquals(MediaType.Audio, mediaTypeOf("audio/flac", "clip.mkv"))
        assertEquals(MediaType.Video, mediaTypeOf("video/x-ms-wmv", "song.mp3"))
    }

    @Test
    fun `the extension decides when the MIME type says nothing`() {
        assertEquals(MediaType.Audio, mediaTypeOf("application/octet-stream", "Album.APE"))
        assertEquals(MediaType.Audio, mediaTypeOf(null, "track.dsf"))
        assertEquals(MediaType.Video, mediaTypeOf("application/vnd.rn-realmedia-vbr", "film.rmvb"))
    }

    @Test
    fun `an unknown file counts as video`() {
        assertEquals(MediaType.Video, mediaTypeOf(null, "no-extension"))
    }
}
