package com.onthecrow.projectcologne.library.mapper

import com.onthecrow.projectcologne.core.designsystem.util.formatPlaybackTime
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.library.domain.model.MediaFile
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying
import java.util.Locale

internal fun MediaFile.toItem(): LibraryItem = LibraryItem(
    uri = uri,
    name = name,
    details = listOfNotNull(artist, durationMs?.let(::formatPlaybackTime), sizeBytes?.let(::formatSize)).joinToString(" · "),
    type = type,
    artist = artist,
)

internal fun LibraryItem.toMedia(): PlaybackMedia = PlaybackMedia(
    uri = uri,
    title = name,
    kind = if (type == MediaType.Video) MediaKind.Video else MediaKind.Audio,
    subtitle = artist,
)

internal fun PlaybackState.toNowPlaying(): NowPlaying? {
    val media = media?.takeIf { it.kind == MediaKind.Audio } ?: return null
    return NowPlaying(
        uri = media.uri,
        title = media.title,
        artist = media.subtitle,
        isPlaying = playWhenReady,
        isTitleKnown = isTagsRead,
        positionMs = positionMs,
        durationMs = durationMs,
        isSeekable = isSeekable,
        isAdvancing = playWhenReady && status == PlaybackStatus.Ready,
    )
}

private fun formatSize(bytes: Long): String {
    val megabytes = bytes / 1_048_576.0
    return when {
        megabytes >= 1024 -> String.format(Locale.ROOT, "%.2f GB", megabytes / 1024)
        megabytes >= 1 -> String.format(Locale.ROOT, "%.1f MB", megabytes)
        else -> String.format(Locale.ROOT, "%d KB", (bytes + 1023) / 1024)
    }
}
