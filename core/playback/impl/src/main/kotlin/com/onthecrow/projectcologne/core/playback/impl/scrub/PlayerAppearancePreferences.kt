package com.onthecrow.projectcologne.core.playback.impl.scrub

import android.content.Context
import com.onthecrow.projectcologne.core.playback.ArtworkStyle
import com.onthecrow.projectcologne.core.playback.PlayerAppearanceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class PlayerAppearancePreferences(context: Context) : PlayerAppearanceSettings {

    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    // Until one is chosen: the sleeve with the record out of it.
    private val style = MutableStateFlow(
        preferences.getString(KEY_ARTWORK_STYLE, null)?.let { name -> ArtworkStyle.entries.firstOrNull { it.name == name } } ?: ArtworkStyle.Sleeve,
    )

    override val artworkStyle: StateFlow<ArtworkStyle> = style.asStateFlow()

    override fun setArtworkStyle(style: ArtworkStyle) {
        this.style.value = style
        preferences.edit().putString(KEY_ARTWORK_STYLE, style.name).apply()
    }

    private companion object {
        const val FILE = "player_appearance"
        const val KEY_ARTWORK_STYLE = "artwork_style"
    }
}
