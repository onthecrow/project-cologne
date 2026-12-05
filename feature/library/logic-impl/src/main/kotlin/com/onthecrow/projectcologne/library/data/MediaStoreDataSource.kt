package com.onthecrow.projectcologne.library.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map

/**
 * The system media library. It lists a file by its extension, whether or not the device can play it, so
 * MKV, AVI, WMV or FLAC are here; a file with an extension the system doesn't count as media (RMVB, APE,
 * DSF) isn't, and is opened through the file picker instead.
 */
internal class MediaStoreDataSource(private val contentResolver: ContentResolver) {

    /** Queries on collection, then on every change of the collection. Needs the media read permission. */
    fun observe(type: MediaType): Flow<List<MediaFile>> {
        val collection = collection(type)
        return callbackFlow {
            val observer = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
            contentResolver.registerContentObserver(collection, true, observer)
            trySend(Unit)
            awaitClose { contentResolver.unregisterContentObserver(observer) }
        }
            .conflate()
            .map { query(collection, type) }
    }

    private fun query(collection: Uri, type: MediaType): List<MediaFile> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(DURATION)
            if (type == MediaType.Audio) add(MediaStore.Audio.AudioColumns.ARTIST)
            // Deprecated for opening files, still filled in: where to look for a CUE sheet beside one.
            if (type == MediaType.Audio) add(MediaStore.MediaColumns.DATA)
        }.toTypedArray()

        val files = mutableListOf<Pair<MediaFile, String?>>()
        contentResolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val durationColumn = cursor.getColumnIndexOrThrow(DURATION)
            val artistColumn = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
            val pathColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                files += MediaFile(
                    uri = ContentUris.withAppendedId(collection, id).toString(),
                    name = cursor.getString(nameColumn) ?: id.toString(),
                    type = type,
                    durationMs = cursor.getLong(durationColumn).takeIf { it > 0 },
                    sizeBytes = cursor.getLong(sizeColumn).takeIf { it > 0 },
                    artist = if (artistColumn >= 0) cursor.getString(artistColumn)?.takeUnless { it == UNKNOWN_ARTIST } else null,
                ) to (if (pathColumn >= 0) cursor.getString(pathColumn) else null)
            }
        }
        return if (type == MediaType.Audio) CueAlbums.expand(files) else files.map { it.first }
    }

    private fun collection(type: MediaType): Uri {
        val allVolumes = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        return when (type) {
            MediaType.Video ->
                if (allVolumes) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaType.Audio ->
                if (allVolumes) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
    }

    private companion object {
        /** `MediaStore.MediaColumns.DURATION`; the constant is API 29, the column is older. */
        const val DURATION = "duration"

        /** What MediaStore puts in the artist column when the file has no tag. */
        const val UNKNOWN_ARTIST = "<unknown>"
    }
}
