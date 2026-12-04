package com.onthecrow.projectcologne.core.playback

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

/** The cover art of a track: its own, then a better one found online. */
interface CoverArtLoader {
    /**
     * The covers of the track at [uri], no bigger than [maxSizePx] on their longer side, as they are found:
     * the one in the file or its folder first, at once; then the one found online, which takes its place.
     * None, when there is none.
     */
    fun load(uri: String, maxSizePx: Int): Flow<Bitmap>
}
