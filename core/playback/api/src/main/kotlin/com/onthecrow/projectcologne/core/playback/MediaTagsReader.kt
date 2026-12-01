package com.onthecrow.projectcologne.core.playback

/** What a media file's tags say it is; null where a tag is missing or blank. */
data class MediaTags(val title: String?, val artist: String?, val album: String?)

/** Reads the tags of local media files, of any format the app plays. */
interface MediaTagsReader {
    /** Null when the file can't be read. */
    suspend fun read(uri: String): MediaTags?
}
