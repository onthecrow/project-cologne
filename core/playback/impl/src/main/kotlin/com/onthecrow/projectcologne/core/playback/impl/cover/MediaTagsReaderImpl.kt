package com.onthecrow.projectcologne.core.playback.impl.cover

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.MediaTags
import com.onthecrow.projectcologne.core.playback.MediaTagsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** FFmpeg reads the tags of every format the app plays; the platform's retriever is there for when FFmpeg isn't in the app. */
internal class MediaTagsReaderImpl(private val context: Context) : MediaTagsReader {

    override suspend fun read(uri: String): MediaTags? = withContext(Dispatchers.IO) { readBlocking(Uri.parse(uri)) }

    fun readBlocking(uri: Uri): MediaTags? =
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
