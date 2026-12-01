package com.onthecrow.projectcologne.core.playback

import kotlinx.coroutines.flow.StateFlow

/** Where covers may come from. */
interface CoverArtSettings {
    /** Whether a track with no cover of its own may be looked up online by its artist and title. On by default. */
    val isOnlineLookupEnabled: StateFlow<Boolean>

    fun setOnlineLookupEnabled(enabled: Boolean)
}
