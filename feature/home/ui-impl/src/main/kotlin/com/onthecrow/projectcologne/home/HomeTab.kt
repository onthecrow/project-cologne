package com.onthecrow.projectcologne.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.onthecrow.projectcologne.home.ui.R
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/** The sections of the main screen, as its bottom bar has them; each a destination of the screen's own navigation. */
internal enum class HomeTab(@StringRes val label: Int, @DrawableRes val icon: Int) : NavKey {
    Video(R.string.home_tab_video, DesignR.drawable.ic_movie),
    Audio(R.string.home_tab_audio, DesignR.drawable.ic_music_note),
    Browse(R.string.home_tab_browse, DesignR.drawable.ic_folder),
    Playlists(R.string.home_tab_playlists, DesignR.drawable.ic_playlist),
    More(R.string.home_tab_more, DesignR.drawable.ic_more_horiz),
}
