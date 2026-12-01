package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.Context
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class LyricsPreferences(context: Context) : LyricsSettings {

    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val onlineLookup = MutableStateFlow(preferences.getBoolean(KEY_ONLINE_LOOKUP, true))

    override val isOnlineLookupEnabled: StateFlow<Boolean> = onlineLookup.asStateFlow()

    override fun setOnlineLookupEnabled(enabled: Boolean) {
        onlineLookup.value = enabled
        preferences.edit().putBoolean(KEY_ONLINE_LOOKUP, enabled).apply()
    }

    private companion object {
        const val FILE = "lyrics"
        const val KEY_ONLINE_LOOKUP = "online_lookup"
    }
}
