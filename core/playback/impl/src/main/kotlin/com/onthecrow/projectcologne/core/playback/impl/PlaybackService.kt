package com.onthecrow.projectcologne.core.playback.impl

import android.app.PendingIntent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.koin.android.ext.android.inject

/**
 * Keeps audio playing in the background: publishes the player as a media session, and Media3 shows
 * the notification and holds the foreground state while it plays. Bound by [PlaybackControllerImpl]
 * for audio only; the player itself outlives the service.
 */
internal class PlaybackService : MediaSessionService() {

    private val playerHolder: PlayerHolder by inject()
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val builder = MediaSession.Builder(this, playerHolder.player)
        packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
            builder.setSessionActivity(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        }
        session = builder.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        // The player belongs to PlayerHolder: only the session goes.
        session?.release()
        session = null
        super.onDestroy()
    }
}
