package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.Context
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class LyricsPreferences(context: Context) : LyricsSettings {

    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    /** Kept apart: one entry per song. */
    private val choices = context.getSharedPreferences(CHOICES_FILE, Context.MODE_PRIVATE)
    private val onlineLookup = MutableStateFlow(preferences.getBoolean(KEY_ONLINE_LOOKUP, true))

    override val isOnlineLookupEnabled: StateFlow<Boolean> = onlineLookup.asStateFlow()

    override fun setOnlineLookupEnabled(enabled: Boolean) {
        onlineLookup.value = enabled
        preferences.edit().putBoolean(KEY_ONLINE_LOOKUP, enabled).apply()
    }

    /** Bumped on every choice, for those watching one to look again. */
    private val choiceChanges = MutableStateFlow(0)

    override fun chosenLyrics(uri: String): Flow<String?> =
        choiceChanges.map { choices.getString(uri, null) }.distinctUntilChanged()

    override fun setChosenLyrics(uri: String, id: String) {
        choices.edit().putString(uri, id).apply()
        choiceChanges.update { it + 1 }
    }

    private companion object {
        const val FILE = "lyrics"
        const val CHOICES_FILE = "lyrics_choices"
        const val KEY_ONLINE_LOOKUP = "online_lookup"
    }
}
