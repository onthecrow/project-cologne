package com.onthecrow.projectcologne.core.playback.impl.cover

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.playback.MediaTags
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** FFmpeg reads the tags of every format the app plays; the platform's retriever is there for when FFmpeg isn't in the app. */
internal class MediaTagsReaderImpl(private val context: Context) : MediaTagsReader {

    override suspend fun read(uri: String): MediaTags? = withContext(Dispatchers.IO) { readBlocking(Uri.parse(uri)) }

    /** A track of an album image is what its CUE sheet says; the album, if the sheet has none, the image's. */
    fun readBlocking(uri: Uri): MediaTags? {
        val range = MediaRange.parse(uri.toString()) ?: return fileTags(uri)
        val album = range.album ?: fileTags(Uri.parse(range.fileUri))?.album
        return MediaTags(range.title, range.artist, album)
    }

    private fun fileTags(uri: Uri): MediaTags? =
        FfmpegCoverArt.readTags(context, uri)?.let { MediaTags(it.title, it.artist, it.album) } ?: retrieverTags(uri)

    private fun retrieverTags(uri: Uri): MediaTags? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            MediaTags(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf(String::isNotBlank),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf(String::isNotBlank),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf(String::isNotBlank),
            )
        } catch (error: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }
}
