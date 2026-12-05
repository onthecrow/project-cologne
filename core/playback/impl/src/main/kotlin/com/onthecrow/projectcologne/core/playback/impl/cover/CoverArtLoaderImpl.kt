package com.onthecrow.projectcologne.core.playback.impl.cover

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.CoverArtLoader
import com.onthecrow.projectcologne.core.playback.CoverArtSettings
import com.onthecrow.projectcologne.core.playback.MediaRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException

/**
 * The track's own cover first, shown at once: the picture in the file (FFmpeg reads the tags of every
 * format the app plays, the platform's retriever is there for when FFmpeg isn't in the app), else the
 * picture next to the file, `cover.jpg`, `folder.jpg` and the like, as rips of whole albums keep it,
 * through the media library's thumbnail, which looks in the file's folder without the app needing access
 * to images. Then, while [settings] allow it, the cover found online by the artist and title in the tags
 * or the file's name, in its place: usually sharper than the one in the file. Kept in the cache once found.
 */
internal class CoverArtLoaderImpl(
    private val context: Context,
    private val settings: CoverArtSettings,
    private val online: OnlineCoverArt,
    private val tagsReader: MediaTagsReaderImpl,
) : CoverArtLoader {

    override fun load(uri: String, maxSizePx: Int): Flow<Bitmap> = flow {
        // A track of an album image: the image's cover, looked up online as the track.
        val file = Uri.parse(MediaRange.fileUriOf(uri))
        val own = (FfmpegCoverArt.read(context, file) ?: retrieverPicture(file))?.let { decode(it, maxSizePx) }
            ?: folderPicture(file, maxSizePx)
        own?.let { emit(it) }
        onlinePicture(Uri.parse(uri), maxSizePx)?.let { emit(it) }
    }.flowOn(Dispatchers.IO)

    private fun onlinePicture(uri: Uri, maxSizePx: Int): Bitmap? {
        if (!settings.isOnlineLookupEnabled.value) return null
        val tags = tagsReader.readBlocking(uri)
        val query = CoverQuery.of(tags?.title, tags?.artist, tags?.album, FfmpegCoverArt.fileName(context, uri)) ?: return null
        return online.find(query)?.let { decode(it, maxSizePx) }
    }

    private fun retrieverPicture(uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture
        } catch (error: RuntimeException) {
            Log.w(TAG, "No embedded picture from $uri", error)
            null
        } finally {
            retriever.release()
        }
    }

    private fun folderPicture(uri: Uri, maxSizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Before scoped storage the app reads the folder itself.
            return filePath(uri)?.let(::File)?.parentFile?.let { folder -> pictureIn(folder)?.let { decodeFile(it, maxSizePx) } }
        }
        val mediaUri = mediaStoreUri(uri) ?: return null
        return try {
            context.contentResolver.loadThumbnail(mediaUri, Size(maxSizePx, maxSizePx), null)
        } catch (error: IOException) {
            // No picture in the file or the folder.
            null
        } catch (error: RuntimeException) {
            Log.w(TAG, "No thumbnail for $mediaUri", error)
            null
        }
    }

    /** [uri] in the media library: as it is, or found there by its path. */
    private fun mediaStoreUri(uri: Uri): Uri? {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) return uri.takeIf { it.authority == MediaStore.AUTHORITY }
        val path = filePath(uri) ?: return null
        // The library keeps the real path: /storage/emulated/0/…, not the /sdcard/… that links to it.
        val realPath = try {
            File(path).canonicalPath
        } catch (error: IOException) {
            path
        }
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        return try {
            @Suppress("DEPRECATION") // DATA is still the way to find a file by its path.
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DATA} IN (?, ?)",
                arrayOf(realPath, path),
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) ContentUris.withAppendedId(collection, cursor.getLong(0)) else null }
        } catch (error: RuntimeException) {
            Log.w(TAG, "Not in the media library: $path", error)
            null
        }
    }

    private fun filePath(uri: Uri): String? = if (uri.scheme == ContentResolver.SCHEME_FILE) uri.path else null

    /** The cover among the pictures in [folder], by the names players have agreed on. */
    private fun pictureIn(folder: File): File? {
        val pictures = folder.listFiles { file ->
            file.isFile && file.extension.lowercase() in PICTURE_EXTENSIONS
        }?.takeIf { it.isNotEmpty() } ?: return null
        return FOLDER_PICTURE_NAMES.firstNotNullOfOrNull { name ->
            pictures.firstOrNull { it.nameWithoutExtension.lowercase().startsWith(name) }
        }
    }

    private fun decode(bytes: ByteArray, maxSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, maxSizePx) ?: return null }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun decodeFile(file: File, maxSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, maxSizePx) ?: return null }
        return BitmapFactory.decodeFile(file.path, options)
    }

    /** Halvings that keep the picture at least [maxSizePx]; null when it isn't a picture. */
    private fun sampleSize(bounds: BitmapFactory.Options, maxSizePx: Int): Int? {
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= maxSizePx) sampleSize *= 2
        return sampleSize
    }

    private companion object {
        const val TAG = "CoverArt"
        val PICTURE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

        /** In order of preference; a name may go on, as in `AlbumArt_{…}_Large.jpg` or `cover (front).png`. */
        val FOLDER_PICTURE_NAMES = listOf("cover", "folder", "front", "albumart", "album")
    }
}
