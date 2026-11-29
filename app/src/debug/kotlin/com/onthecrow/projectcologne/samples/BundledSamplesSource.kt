package com.onthecrow.projectcologne.samples

import android.content.Context
import android.net.Uri
import android.util.Log
import com.onthecrow.projectcologne.library.domain.PinnedMediaSource
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * The test media in `assets/samples/{video,audio}`, made by `samples/generate.sh`. They are copied out
 * to app storage once per install or update and listed as `file://` addresses: a compressed asset has no
 * file descriptor for FFmpeg to read.
 */
internal class BundledSamplesSource(private val context: Context) : PinnedMediaSource {

    private val mutex = Mutex()
    private val root = File(context.noBackupFilesDir, ASSET_ROOT)

    /** Call on a background thread. */
    override suspend fun mediaFiles(type: MediaType): List<MediaFile> {
        mutex.withLock { copyIfOutdated() }
        val folder = when (type) {
            MediaType.Video -> VIDEO_FOLDER
            MediaType.Audio -> AUDIO_FOLDER
        }
        return File(root, folder).listFiles().orEmpty()
            .filter(File::isFile)
            .sortedBy { it.name.lowercase() }
            .map { file ->
                MediaFile(
                    uri = Uri.fromFile(file).toString(),
                    name = file.name,
                    type = type,
                    sizeBytes = file.length(),
                )
            }
    }

    /** A new install or update may carry other samples: copy them all again then. */
    private fun copyIfOutdated() {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
        val stamp = File(root, STAMP_FILE)
        if (stamp.isFile && stamp.readText() == version) return

        root.deleteRecursively()
        listOf(VIDEO_FOLDER, AUDIO_FOLDER).forEach { folder ->
            val target = File(root, folder).apply { mkdirs() }
            context.assets.list("$ASSET_ROOT/$folder").orEmpty().forEach { name ->
                context.assets.open("$ASSET_ROOT/$folder/$name").use { input ->
                    File(target, name).outputStream().use(input::copyTo)
                }
            }
        }
        stamp.writeText(version)
        Log.i(TAG, "Samples copied to $root")
    }

    private companion object {
        const val TAG = "BundledSamples"
        const val ASSET_ROOT = "samples"
        const val VIDEO_FOLDER = "video"
        const val AUDIO_FOLDER = "audio"
        const val STAMP_FILE = ".version"
    }
}
