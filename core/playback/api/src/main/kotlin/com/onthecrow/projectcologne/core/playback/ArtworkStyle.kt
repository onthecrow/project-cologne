package com.onthecrow.projectcologne.core.playback

import kotlinx.coroutines.flow.StateFlow

/**
 * How the audio screen shows what plays, and what dragging through it sounds like. A new style (a
 * cassette, say) is a new entry here, a view for it on the audio screen, which `when` over the styles
 * asks for, and, if it sounds, a [ScrubSoundStyle] with its voice.
 */
enum class ArtworkStyle(val scrubSound: ScrubSoundStyle?) {
    /** The cover as it is; dragging is silent and the music plays on. */
    Cover(scrubSound = null),

    /** A record with the cover on its label, turned by hand while dragging, and sounding so. */
    Vinyl(scrubSound = ScrubSoundStyle.Vinyl),

    /** A cassette with the cover on its label and the track written on it; its reels wind as it plays. Silent to touch. */
    Cassette(scrubSound = null),

    /**
     * The cover as a sleeve with the record out of it and a tonearm moving across it as the track plays;
     * changing track, the record goes back in and the sleeves fly past. The record is the vinyl one,
     * turned by hand and sounding so.
     */
    Sleeve(scrubSound = ScrubSoundStyle.Vinyl),
}

/** The settings of how the player looks. */
interface PlayerAppearanceSettings {
    val artworkStyle: StateFlow<ArtworkStyle>

    fun setArtworkStyle(style: ArtworkStyle)
}

/** The sound of the music being dragged through by hand. */
enum class ScrubSoundStyle {
    /** A record under the hand: the music at the hand's speed, either way, dull at the edges, with crackle. */
    Vinyl,
}

/**
 * The music of a track sounding as the user drags through it, faster or slower, backwards too, as a
 * record or tape does under the hand. The music itself plays on in the player meanwhile unless the
 * caller holds it (see [PlaybackController.setScrubbing]). Call from the main thread.
 */
interface ScrubSound {
    /** Gets the audio around [aroundMs] of [uri] ready in the background, so the first drag sounds at once. */
    fun prepare(uri: String, aroundMs: Long)

    /** The hand is on the track at [positionMs]: from now on its moves sound in [style]. */
    fun start(style: ScrubSoundStyle, positionMs: Long)

    /** The hand moved to [positionMs]. */
    fun moveTo(positionMs: Long)

    /** The hand let go: the sound fades out. */
    fun stop()
}
