package com.onthecrow.projectcologne.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.onthecrow.projectcologne.audiolibrary.AudioLibrary
import com.onthecrow.projectcologne.audioplayer.MiniPlayer
import com.onthecrow.projectcologne.core.designsystem.component.MediaListMessageView
import com.onthecrow.projectcologne.home.ui.R
import com.onthecrow.projectcologne.home.view.HomeNavigationBar
import com.onthecrow.projectcologne.videolibrary.VideoLibrary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.koinInject
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/**
 * The main screen: the selected section under the top bar, and floating over its bottom the audio playing
 * (the player made small) and the bar of the sections. The sections and the small player are the other
 * features', through their `ui-api`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeState,
    modifier: Modifier = Modifier,
    eventFlow: Flow<HomeEvent> = emptyFlow(),
    onEvent: (HomeEvent) -> Unit = {},
) {
    // Any type: the files worth opening this way are the ones the system doesn't call media.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onEvent(HomeEvent.OnFilePick(uri?.toString()))
    }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            if (event == HomeEvent.OnOpenFileClick) filePicker.launch(arrayOf("*/*"))
        }
    }
    val miniPlayer: MiniPlayer = koinInject()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    val isLibrary = state.tab == HomeTab.Video || state.tab == HomeTab.Audio
                    Text(stringResource(if (isLibrary) R.string.home_title else state.tab.label))
                },
                actions = {
                    IconButton(onClick = { onEvent(HomeEvent.OnOpenFileClick) }) {
                        Icon(
                            painter = painterResource(DesignR.drawable.ic_folder_open),
                            contentDescription = stringResource(R.string.home_open_file),
                        )
                    }
                },
            )
        },
        // The bottom is the floating bar's, the content scrolling under it.
        contentWindowInsets = WindowInsets.statusBars,
    ) { padding ->
        // How tall what floats at the bottom is: the content keeps clear of it at its end.
        var bottomHeight by remember { mutableStateOf(0.dp) }
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            HomeSections(state, onEvent, contentPadding = PaddingValues(bottom = bottomHeight))
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomHeight = with(density) { it.height.toDp() } },
            ) {
                // As wide as the bar under it.
                miniPlayer.Content(Modifier.padding(horizontal = 12.dp))
                HomeNavigationBar(
                    selected = state.tab,
                    onSelect = { onEvent(HomeEvent.OnTabSelect(it)) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * The sections, one at a time, as the screen's own Navigation 3 stack: the first, and the one selected
 * over it, so going back from another section goes to the first and from the first leaves the screen.
 */
@Composable
private fun HomeSections(state: HomeState, onEvent: (HomeEvent) -> Unit, contentPadding: PaddingValues) {
    val videoLibrary: VideoLibrary = koinInject()
    val audioLibrary: AudioLibrary = koinInject()
    val backStack = remember(state.tab) { listOfNotNull(HomeTab.Video, state.tab.takeIf { it != HomeTab.Video }) }
    NavDisplay(
        backStack = backStack,
        onBack = { onEvent(HomeEvent.OnTabSelect(HomeTab.Video)) },
        transitionSpec = { fadeIn(tween(TAB_FADE_MS)) togetherWith fadeOut(tween(TAB_FADE_MS)) },
        popTransitionSpec = { fadeIn(tween(TAB_FADE_MS)) togetherWith fadeOut(tween(TAB_FADE_MS)) },
        predictivePopTransitionSpec = { fadeIn(tween(TAB_FADE_MS)) togetherWith fadeOut(tween(TAB_FADE_MS)) },
        entryProvider = { tab ->
            NavEntry(tab) {
                when (tab) {
                    HomeTab.Video -> videoLibrary.Content(contentPadding, Modifier.fillMaxSize())
                    HomeTab.Audio -> audioLibrary.Content(contentPadding, Modifier.fillMaxSize())
                    HomeTab.Browse, HomeTab.Playlists, HomeTab.More -> StubView(tab, contentPadding)
                }
            }
        },
    )
}

/** A section still to come. */
@Composable
private fun StubView(tab: HomeTab, contentPadding: PaddingValues) {
    MediaListMessageView(
        text = stringResource(tab.label),
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        Text(
            text = stringResource(R.string.home_stub_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val TAB_FADE_MS = 150
