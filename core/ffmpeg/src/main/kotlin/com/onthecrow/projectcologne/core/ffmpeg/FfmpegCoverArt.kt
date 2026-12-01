package com.onthecrow.projectcologne.core.ffmpeg

import android.content.Context
import android.net.Uri

/** Cover art and tags of a local media file, through FFmpeg: ID3, FLAC and Vorbis pictures, MP4, APE and WavPack tags, Matroska attachments. */
object FfmpegCoverArt {

    /** What a file's tags say it is; null where a tag is missing or blank. */
    data class Tags(val title: String?, val artist: String?, val album: String?)

    /**
     * The picture's bytes as the file keeps them (JPEG or PNG usually), the front cover when the file says
     * which. Null when there is none, FFmpeg isn't in the app or [uri] isn't a local file. Blocking.
     */
    fun read(context: Context, uri: Uri): ByteArray? {
        val descriptor = FfmpegDemuxer.openDescriptor(context, uri) ?: return null
        // The native side closes the descriptor.
        return nativeRead(descriptor.detachFd(), FfmpegDemuxer.displayName(context, uri))
    }

    /** The title, artist and album tags; null when FFmpeg can't open the file. Blocking. */
    fun readTags(context: Context, uri: Uri): Tags? {
        val descriptor = FfmpegDemuxer.openDescriptor(context, uri) ?: return null
        val values = nativeReadTags(descriptor.detachFd(), FfmpegDemuxer.displayName(context, uri)) ?: return null
        return Tags(title = clean(values[0]), artist = clean(values[1]), album = clean(values[2]))
    }

    /** The song texts in the file's tags, as they are: plain or LRC. Empty when there are none. Blocking. */
    fun readLyrics(context: Context, uri: Uri): List<String> {
        val descriptor = FfmpegDemuxer.openDescriptor(context, uri) ?: return emptyList()
        return nativeReadLyrics(descriptor.detachFd(), FfmpegDemuxer.displayName(context, uri))
            ?.mapNotNull { it?.removePrefix("\uFEFF")?.takeIf(String::isNotBlank) }
            .orEmpty()
    }

    /** The file's name with its extension, which a content address usually hides; null when unknown. */
    fun fileName(context: Context, uri: Uri): String? = FfmpegDemuxer.displayName(context, uri)

    /** Some taggers start every UTF-8 value with a byte order mark, and fill an empty one with " / ": neither is text. */
    private fun clean(value: String?): String? =
        value?.removePrefix("\uFEFF")?.trim()?.takeIf { text -> text.any(Char::isLetterOrDigit) }

    @JvmStatic
    private external fun nativeRead(fd: Int, name: String?): ByteArray?

    @JvmStatic
    private external fun nativeReadLyrics(fd: Int, name: String?): Array<String?>?

    @JvmStatic
    private external fun nativeReadTags(fd: Int, name: String?): Array<String?>?
}
