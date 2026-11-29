package com.onthecrow.projectcologne.library.data

import android.content.ContentResolver
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType

/** Name, size and type of a single file by its address. */
internal class DocumentDataSource(private val contentResolver: ContentResolver) {

    fun resolve(uri: String): MediaFile {
        val parsed = uri.toUri()
        var name: String? = null
        var size: Long? = null
        if (parsed.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                contentResolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            name = cursor.getString(0)
                            size = if (cursor.isNull(1)) null else cursor.getLong(1)
                        }
                    }
            } catch (error: RuntimeException) {
                // Providers of other apps throw what they like; the name is only for display.
                Log.w(TAG, "No metadata for $uri", error)
            }
        }
        val displayName = name ?: parsed.lastPathSegment ?: uri
        return MediaFile(
            uri = uri,
            name = displayName,
            type = mediaTypeOf(
                mimeType = if (parsed.scheme == ContentResolver.SCHEME_CONTENT) contentResolver.getType(parsed) else null,
                fileName = displayName,
            ),
            sizeBytes = size?.takeIf { it > 0 },
        )
    }

    private companion object {
        const val TAG = "DocumentDataSource"
    }
}
