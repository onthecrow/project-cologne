package com.onthecrow.projectcologne.audiolibrary.data

import android.util.Log
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.media.MediaFile
import java.io.File
import java.io.IOException

/**
 * Album images listed by their tracks: a file a CUE sheet beside it splits into tracks is replaced by
 * them, each a [MediaRange] of it. Reading the sheets needs access to all files (Android 11+): the media
 * permission doesn't show text files. Without it the files stay as they are.
 */
internal object CueAlbums {

    private const val TAG = "CueAlbums"

    /** [files] in order, the images among them replaced by their tracks; found by their [MediaFile.path]. */
    fun expand(files: List<MediaFile>): List<MediaFile> {
        val tracks = mutableMapOf<String, List<MediaFile>>()
        files.mapNotNull { file -> file.path?.let(::File)?.parentFile }.distinct().forEach { folder ->
            tracksIn(folder, files).let(tracks::putAll)
        }
        return files.flatMap { file -> file.path?.let(tracks::get) ?: listOf(file) }
    }

    /** The tracks of the images in [folder], by the image's path. */
    private fun tracksIn(folder: File, files: List<MediaFile>): Map<String, List<MediaFile>> {
        // Null without access, as for a folder that isn't there.
        val sheets = folder.listFiles { file -> file.isFile && file.extension.equals("cue", ignoreCase = true) }
        if (sheets.isNullOrEmpty()) return emptyMap()
        val here = files.filter { file -> file.path?.let(::File)?.parentFile == folder }
        val result = mutableMapOf<String, List<MediaFile>>()
        for (sheetFile in sheets) {
            val sheet = try {
                CueSheet.parse(sheetFile.readBytes())
            } catch (error: IOException) {
                Log.w(TAG, "Can't read ${sheetFile.name}", error)
                continue
            }
            for (image in sheet.files) {
                // One track is a file of its own, its own tags better than the sheet.
                if (image.tracks.size < 2) continue
                val file = imageFor(image.name, here) ?: continue
                result[file.path!!] = tracksOf(sheet, image, file)
            }
        }
        return result
    }

    /** The file [name] means: by its name, else by its name without the extension (rips get re-encoded). */
    private fun imageFor(name: String, files: List<MediaFile>): MediaFile? {
        val fileName = name.substringAfterLast('/').substringAfterLast('\\')
        return files.firstOrNull { file -> File(file.path!!).name.equals(fileName, ignoreCase = true) }
            ?: files.firstOrNull { file -> File(file.path!!).nameWithoutExtension.equals(fileName.substringBeforeLast('.'), ignoreCase = true) }
    }

    private fun tracksOf(sheet: CueSheet, image: CueSheet.File, file: MediaFile): List<MediaFile> =
        image.tracks.mapIndexed { index, track ->
            val endMs = image.tracks.getOrNull(index + 1)?.startMs
            val artist = track.performer ?: sheet.performer
            val range = MediaRange(
                fileUri = file.uri,
                startMs = track.startMs,
                endMs = endMs,
                title = track.title,
                artist = artist,
                album = sheet.title,
            )
            val durationMs = (endMs ?: file.durationMs)?.minus(track.startMs)?.takeIf { it > 0 }
            MediaFile(
                uri = range.uri,
                name = track.title ?: "%02d".format(track.number),
                type = file.type,
                durationMs = durationMs,
                // Its share of the image, as long as it is of the whole: about what the track takes.
                sizeBytes = file.sizeBytes?.let { size ->
                    durationMs?.let { length -> file.durationMs?.takeIf { it > 0 }?.let { size * length / it } }
                },
                artist = artist,
            )
        }
}
