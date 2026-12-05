package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * What floats over a screen's content, a bottom bar or the player made small: one colour, one elevation
 * and one shadow for all of them, so they look alike side by side.
 */
@Composable
fun FloatingSurface(shape: Shape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        content = content,
    )
}
