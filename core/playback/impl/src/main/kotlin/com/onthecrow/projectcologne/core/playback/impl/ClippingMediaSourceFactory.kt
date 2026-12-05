package com.onthecrow.projectcologne.core.playback.impl

import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * [delegate]'s sources, clipped to their item's [MediaItem.ClippingConfiguration] (a track of an album
 * image): a progressive source plays the whole file whatever the item says, only the default factory
 * clips, and it doesn't take the app's extractors.
 */
@UnstableApi
internal class ClippingMediaSourceFactory(private val delegate: MediaSource.Factory) : MediaSource.Factory {

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory =
        apply { delegate.setDrmSessionManagerProvider(drmSessionManagerProvider) }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory =
        apply { delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy) }

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val source = delegate.createMediaSource(mediaItem)
        val clipping = mediaItem.clippingConfiguration
        if (clipping == MediaItem.ClippingConfiguration.UNSET) return source
        return ClippingMediaSource.Builder(source)
            .setStartPositionUs(clipping.startPositionUs)
            .setEndPositionUs(clipping.endPositionUs)
            .setEnableInitialDiscontinuity(!clipping.startsAtKeyFrame)
            .setAllowDynamicClippingUpdates(clipping.relativeToLiveWindow)
            .setRelativeToDefaultPosition(clipping.relativeToDefaultPosition)
            .build()
    }
}
