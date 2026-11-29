package com.onthecrow.projectcologne.core.playback

import kotlinx.coroutines.flow.Flow

/**
 * The player's internals, refreshed a few times a second while collected. Bound in debug builds only:
 * screens ask for it with `getOrNull()` and show nothing without it.
 */
interface PlaybackDiagnostics {
    val debugInfo: Flow<PlaybackDebugInfo>
}
