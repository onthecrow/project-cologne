package com.onthecrow.projectcologne

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.lifecycleScope
import com.onthecrow.projectcologne.audioplayer.AudioPlayerDestination
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.navigation.NavigationProvider
import com.onthecrow.projectcologne.core.navigation.Navigator
import com.onthecrow.projectcologne.library.domain.ResolveMediaFileUseCase
import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.videoplayer.VideoPlayerDestination
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val navigationProvider: NavigationProvider by inject()
    private val navigator: Navigator by inject()
    private val resolveMediaFileUseCase: ResolveMediaFileUseCase by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CologneTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        // Test tags readable by UiAutomator as resource ids: the baseline profile generator
                        // finds what it taps by them.
                        .semantics { testTagsAsResourceId = true },
                ) {
                    navigationProvider.Navigation(Modifier.fillMaxSize())
                }
            }
        }
        // A restored activity has the player screen in its back stack already.
        if (savedInstanceState == null) openSharedFile(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openSharedFile(intent)
    }

    /** "Open with" from another app: straight to the video or audio player of the file. */
    private fun openSharedFile(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        val uri = intent.data?.toString() ?: return
        val mimeType = intent.type
        lifecycleScope.launch {
            val file = resolveMediaFileUseCase(uri, mimeType)
            navigator.navigate(
                when (file.type) {
                    MediaType.Video -> VideoPlayerDestination(file.uri, file.name)
                    MediaType.Audio -> AudioPlayerDestination(file.uri, file.name, file.artist)
                },
            )
        }
    }
}
