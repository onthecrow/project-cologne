package com.onthecrow.projectcologne.videoplayer.view

import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The picture, fitted into the available space by [aspectRatio] (zero: not known yet, fill the space).
 * [onSurfaceChange] gets the surface when it appears and null right before it is destroyed.
 */
@Composable
internal fun VideoSurfaceView(
    aspectRatio: Float,
    onSurfaceChange: (Surface?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSurfaceChange by rememberUpdatedState(onSurfaceChange)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val surfaceModifier = if (aspectRatio > 0f) {
            val isWiderThanSpace = aspectRatio > maxWidth / maxHeight
            Modifier.aspectRatio(aspectRatio, matchHeightConstraintsFirst = !isWiderThanSpace)
        } else {
            Modifier.fillMaxSize()
        }
        AndroidView(
            modifier = surfaceModifier,
            factory = { context ->
                SurfaceView(context).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = currentOnSurfaceChange(holder.surface)
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(holder: SurfaceHolder) = currentOnSurfaceChange(null)
                    })
                }
            },
        )
    }
}
