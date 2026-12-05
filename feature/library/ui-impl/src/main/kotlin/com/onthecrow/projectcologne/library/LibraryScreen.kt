package com.onthecrow.projectcologne.library

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying
import com.onthecrow.projectcologne.library.ui.R
import com.onthecrow.projectcologne.library.view.MediaFileItemView
import com.onthecrow.projectcologne.library.view.NowPlayingBarView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

private val MEDIA_PERMISSIONS: Array<String> = when {
    // With "selected videos only" the system grants the last one instead of READ_MEDIA_VIDEO.
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Any of them is enough: the library shows what the system lets it see. */
private fun Context.hasMediaPermission(): Boolean =
    MEDIA_PERMISSIONS.any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    state: LibraryState,
    modifier: Modifier = Modifier,
    eventFlow: Flow<LibraryEvent> = emptyFlow(),
    onEvent: (LibraryEvent) -> Unit = {},
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onEvent(LibraryEvent.OnPermissionCheck(context.hasMediaPermission(), hasAllFilesAccess()))
    }
    // Any type: the files worth opening this way are the ones the system doesn't call media.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onEvent(LibraryEvent.OnFilePick(uri?.toString()))
    }

    // The permission can change in the system settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        onEvent(LibraryEvent.OnPermissionCheck(context.hasMediaPermission(), hasAllFilesAccess()))
        onPauseOrDispose {}
    }
    var permissionAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.permissionGranted) {
        if (state.permissionGranted == false && !permissionAsked) {
            permissionAsked = true
            permissionLauncher.launch(MEDIA_PERMISSIONS)
        }
    }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            when (event) {
                LibraryEvent.OnOpenFileClick -> filePicker.launch(arrayOf("*/*"))
                LibraryEvent.OnGrantPermissionClick -> permissionLauncher.launch(MEDIA_PERMISSIONS)
                LibraryEvent.OnAllFilesAccessClick -> context.openAllFilesAccessSettings()
                else -> Unit
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.library_title)) },
                actions = {
                    IconButton(onClick = { onEvent(LibraryEvent.OnOpenFileClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_folder_open),
                            contentDescription = stringResource(R.string.library_open_file),
                        )
                    }
                },
            )
        },
        bottomBar = {
            state.nowPlaying?.let { nowPlaying ->
                NowPlayingBarView(
                    nowPlaying = nowPlaying,
                    onClick = { onEvent(LibraryEvent.OnNowPlayingClick(it)) },
                    onToggleClick = { onEvent(LibraryEvent.OnNowPlayingToggleClick(it)) },
                    onSeek = { onEvent(LibraryEvent.OnNowPlayingSeek(it)) },
                    onSeekFinish = { onEvent(LibraryEvent.OnNowPlayingSeekFinish(it)) },
                    levels = state.nowPlayingWaveform?.levels,
                    seekPositionMs = state.nowPlayingSeekMs,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                MediaType.entries.forEach { type ->
                    Tab(
                        selected = state.selectedTab == type,
                        onClick = { onEvent(LibraryEvent.OnTabSelect(type)) },
                        text = {
                            Text(stringResource(if (type == MediaType.Video) R.string.library_tab_video else R.string.library_tab_audio))
                        },
                    )
                }
            }
            val items = state.selectedItems
            when {
                state.permissionGranted == false -> PermissionView(
                    onGrantClick = { onEvent(LibraryEvent.OnGrantPermissionClick) },
                )
                items == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                items.isEmpty() -> EmptyView(type = state.selectedTab)
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (state.selectedTab == MediaType.Audio && !state.allFilesAccess && !state.isAllFilesAccessDismissed) {
                        item(key = ALL_FILES_ACCESS_KEY) {
                            AllFilesAccessView(
                                onAllowClick = { onEvent(LibraryEvent.OnAllFilesAccessClick) },
                                onDismissClick = { onEvent(LibraryEvent.OnAllFilesAccessDismiss) },
                            )
                        }
                    }
                    items(items, key = { it.uri }) { item ->
                        MediaFileItemView(
                            item = item,
                            onClick = { onEvent(LibraryEvent.OnFileClick(it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private const val ALL_FILES_ACCESS_KEY = "all-files-access"

/** The offer above the audio: album images by their tracks, for access to all files. */
@Composable
private fun AllFilesAccessView(onAllowClick: () -> Unit, onDismissClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(R.string.library_all_files_text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onDismissClick) { Text(stringResource(R.string.library_all_files_dismiss)) }
                TextButton(onClick = onAllowClick) { Text(stringResource(R.string.library_all_files_allow)) }
            }
        }
    }
}

@Composable
private fun PermissionView(onGrantClick: () -> Unit) {
    MessageView(text = stringResource(R.string.library_permission_text)) {
        Button(onClick = onGrantClick) {
            Text(stringResource(R.string.library_permission_button))
        }
    }
}

@Composable
private fun EmptyView(type: MediaType) {
    MessageView(
        text = stringResource(if (type == MediaType.Video) R.string.library_empty_video else R.string.library_empty_audio),
    ) {
        Text(
            text = stringResource(R.string.library_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MessageView(text: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        content()
    }
}

@Preview
@Composable
private fun LibraryScreenPreview() {
    CologneTheme {
        LibraryScreen(
            state = LibraryState(
                permissionGranted = true,
                videos = listOf(
                    LibraryItem("1", "Big Buck Bunny 1080p.mkv", "9:56 · 263.6 MB", MediaType.Video, null),
                    LibraryItem("2", "holiday.wmv", "48.2 MB", MediaType.Video, null),
                ),
                nowPlaying = NowPlaying("3", "Track 01.flac", "Artist", isPlaying = true),
            ),
        )
    }
}

@Preview
@Composable
private fun LibraryScreenPermissionPreview() {
    CologneTheme {
        LibraryScreen(state = LibraryState(permissionGranted = false))
    }
}
