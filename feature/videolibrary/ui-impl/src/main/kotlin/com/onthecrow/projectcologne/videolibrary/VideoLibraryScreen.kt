package com.onthecrow.projectcologne.videolibrary

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.core.designsystem.component.MediaListItemView
import com.onthecrow.projectcologne.core.designsystem.component.MediaListMessageView
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.videolibrary.ui.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.viewmodel.koinViewModel
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/** The section as other screens show it, through [VideoLibrary]. */
internal class VideoLibraryImpl : VideoLibrary {
    @Composable
    override fun Content(contentPadding: PaddingValues, modifier: Modifier) {
        val viewModel: VideoLibraryViewModel = koinViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        VideoLibraryScreen(state, contentPadding, modifier, viewModel.eventFlow, viewModel::onEvent)
    }
}

private val VIDEO_PERMISSIONS: Array<String> = when {
    // With "selected videos only" the system grants the last one instead of READ_MEDIA_VIDEO.
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
    // Before Android 13 one permission reads both libraries.
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Any of them is enough: the list shows what the system lets it see. */
private fun Context.hasVideoPermission(): Boolean =
    VIDEO_PERMISSIONS.any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

@Composable
internal fun VideoLibraryScreen(
    state: VideoLibraryState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    eventFlow: Flow<VideoLibraryEvent> = emptyFlow(),
    onEvent: (VideoLibraryEvent) -> Unit = {},
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onEvent(VideoLibraryEvent.OnPermissionCheck(context.hasVideoPermission()))
    }
    // The permission can change in the system settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        onEvent(VideoLibraryEvent.OnPermissionCheck(context.hasVideoPermission()))
        onPauseOrDispose {}
    }
    LaunchedEffect(state.permissionGranted) {
        if (state.permissionGranted == false && !state.isPermissionAsked) {
            onEvent(VideoLibraryEvent.OnPermissionAsk)
            permissionLauncher.launch(VIDEO_PERMISSIONS)
        }
    }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            if (event == VideoLibraryEvent.OnGrantPermissionClick) permissionLauncher.launch(VIDEO_PERMISSIONS)
        }
    }

    val videos = state.videos
    Box(modifier.fillMaxSize()) {
        when {
            state.permissionGranted == false -> MediaListMessageView(
                text = stringResource(R.string.videolibrary_permission_text),
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            ) {
                Button(onClick = { onEvent(VideoLibraryEvent.OnGrantPermissionClick) }) {
                    Text(stringResource(R.string.videolibrary_permission_button))
                }
            }
            videos == null -> Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            videos.isEmpty() -> MediaListMessageView(
                text = stringResource(R.string.videolibrary_empty),
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            ) {
                Text(
                    text = stringResource(R.string.videolibrary_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
                items(videos, key = { it.uri }) { item ->
                    MediaListItemView(
                        name = item.name,
                        details = item.details,
                        icon = DesignR.drawable.ic_movie,
                        onClick = { onEvent(VideoLibraryEvent.OnVideoClick(item)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun VideoLibraryScreenPreview() {
    CologneTheme {
        VideoLibraryScreen(
            state = VideoLibraryState(
                permissionGranted = true,
                videos = listOf(
                    VideoItem("1", "Big Buck Bunny 1080p.mkv", "9:56 · 263.6 MB"),
                    VideoItem("2", "holiday.wmv", "48.2 MB"),
                ),
            ),
            contentPadding = PaddingValues(),
        )
    }
}
