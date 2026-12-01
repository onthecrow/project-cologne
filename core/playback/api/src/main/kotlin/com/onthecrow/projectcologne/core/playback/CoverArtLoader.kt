package com.onthecrow.projectcologne.core.playback

import android.graphics.Bitmap

/** The cover art a media file carries inside it. */
interface CoverArtLoader {
    /** The picture embedded in the file at [uri], no bigger than [maxSizePx] on its longer side; null when there is none. */
    suspend fun load(uri: String, maxSizePx: Int): Bitmap?
}
