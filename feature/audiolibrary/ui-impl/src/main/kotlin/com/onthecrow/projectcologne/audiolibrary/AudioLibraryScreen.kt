package com.onthecrow.projectcologne.audiolibrary

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.projectcologne.audiolibrary.ui.R
import com.onthecrow.projectcologne.core.designsystem.component.MediaListItemView
import com.onthecrow.projectcologne.core.designsystem.component.MediaListMessageView
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.viewmodel.koinViewModel
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/** The section as other screens show it, through [AudioLibrary]. */
internal class AudioLibraryImpl : AudioLibrary {
    @Composable
    override fun Content(contentPadding: PaddingValues, modifier: Modifier) {
        val viewModel: AudioLibraryViewModel = koinViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        AudioLibraryScreen(state, contentPadding, modifier, viewModel.eventFlow, viewModel::onEvent)
    }
}

/** Before Android 13 one permission reads both libraries. */
private val AUDIO_PERMISSION: String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun Context.hasAudioPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED

/** Android 11+ asks for it on its own page; before, the media permission reads every file. */
private fun hasAllFilesAccess(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

private fun Context.openAllFilesAccessSettings() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    try {
        startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:$packageName".toUri()))
    } catch (error: ActivityNotFoundException) {
        // Some builds have only the list of apps.
        startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

@Composable
internal fun AudioLibraryScreen(
    state: AudioLibraryState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    eventFlow: Flow<AudioLibraryEvent> = emptyFlow(),
    onEvent: (AudioLibraryEvent) -> Unit = {},
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onEvent(AudioLibraryEvent.OnPermissionCheck(context.hasAudioPermission(), hasAllFilesAccess()))
    }
    // The permissions can change in the system settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        onEvent(AudioLibraryEvent.OnPermissionCheck(context.hasAudioPermission(), hasAllFilesAccess()))
        onPauseOrDispose {}
    }
    LaunchedEffect(state.permissionGranted) {
        if (state.permissionGranted == false && !state.isPermissionAsked) {
            onEvent(AudioLibraryEvent.OnPermissionAsk)
            permissionLauncher.launch(AUDIO_PERMISSION)
        }
    }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            when (event) {
                AudioLibraryEvent.OnGrantPermissionClick -> permissionLauncher.launch(AUDIO_PERMISSION)
                AudioLibraryEvent.OnAllFilesAccessClick -> context.openAllFilesAccessSettings()
                else -> Unit
            }
        }
    }

    val tracks = state.tracks
    Box(modifier.fillMaxSize()) {
        when {
            state.permissionGranted == false -> MediaListMessageView(
                text = stringResource(R.string.audiolibrary_permission_text),
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            ) {
                Button(onClick = { onEvent(AudioLibraryEvent.OnGrantPermissionClick) }) {
                    Text(stringResource(R.string.audiolibrary_permission_button))
                }
            }
            tracks == null -> Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            tracks.isEmpty() -> MediaListMessageView(
                text = stringResource(R.string.audiolibrary_empty),
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            ) {
                Text(
                    text = stringResource(R.string.audiolibrary_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
                if (!state.allFilesAccess && !state.isAllFilesAccessDismissed) {
                    item(key = ALL_FILES_ACCESS_KEY) {
                        AllFilesAccessView(
                            onAllowClick = { onEvent(AudioLibraryEvent.OnAllFilesAccessClick) },
                            onDismissClick = { onEvent(AudioLibraryEvent.OnAllFilesAccessDismiss) },
                        )
                    }
                }
                items(tracks, key = { it.uri }) { item ->
                    MediaListItemView(
                        name = item.name,
                        details = item.details,
                        icon = DesignR.drawable.ic_music_note,
                        onClick = { onEvent(AudioLibraryEvent.OnTrackClick(item)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private const val ALL_FILES_ACCESS_KEY = "all-files-access"

/** The offer above the tracks: album images by their tracks, for access to all files. */
@Composable
private fun AllFilesAccessView(onAllowClick: () -> Unit, onDismissClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(R.string.audiolibrary_all_files_text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onDismissClick) { Text(stringResource(R.string.audiolibrary_all_files_dismiss)) }
                TextButton(onClick = onAllowClick) { Text(stringResource(R.string.audiolibrary_all_files_allow)) }
            }
        }
    }
}

@Preview
@Composable
private fun AudioLibraryScreenPreview() {
    CologneTheme {
        AudioLibraryScreen(
            state = AudioLibraryState(
                permissionGranted = true,
                tracks = listOf(
                    AudioItem("1", "Tier", "Rammstein · 6:15 · 14.2 MB", "Rammstein"),
                    AudioItem("2", "Nebel.m4a", "Rammstein · 4:54 · 35.0 MB", "Rammstein"),
                ),
            ),
            contentPadding = PaddingValues(),
        )
    }
}
