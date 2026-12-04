package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.designsystem.component.RepeatButtonMode
import com.onthecrow.projectcologne.core.playback.RepeatMode

internal fun RepeatMode.toButton(): RepeatButtonMode = when (this) {
    RepeatMode.Off -> RepeatButtonMode.Off
    RepeatMode.All -> RepeatButtonMode.All
    RepeatMode.One -> RepeatButtonMode.One
}
