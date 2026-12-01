package com.onthecrow.projectcologne.library.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType

/** Name, size and type of a single file by its address. */
internal class DocumentDataSource(private val contentResolver: ContentResolver) {

    /** [mimeTypeHint] is the sender's word for the type, for when the provider has none better. */
    fun resolve(uri: String, mimeTypeHint: String? = null): MediaFile {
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
                mimeType = providerType(parsed)?.takeUnless(::isGeneric) ?: mimeTypeHint?.takeUnless(::isGeneric),
                fileName = displayName,
            ),
            sizeBytes = size?.takeIf { it > 0 },
        )
    }

    private fun providerType(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return try {
            contentResolver.getType(uri)
        } catch (error: RuntimeException) {
            Log.w(TAG, "No type for $uri", error)
            null
        }
    }

    /** A type that says nothing of audio or video: the extension decides instead. */
    private fun isGeneric(mimeType: String): Boolean =
        mimeType == "application/octet-stream" || mimeType == "*/*"

    private companion object {
        const val TAG = "DocumentDataSource"
    }
}
