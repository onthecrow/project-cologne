package com.onthecrow.projectcologne.core.playback

/** A snapshot of the player's internals for the debug overlay, already put into words. */
data class PlaybackDebugInfo(val sections: List<Section>) {

    data class Section(val title: String, val rows: List<Row>)

    /** [isWarning]: something that likely explains a problem (a fallback, dropped frames, an error). */
    data class Row(val label: String, val value: String, val isWarning: Boolean = false)
}
