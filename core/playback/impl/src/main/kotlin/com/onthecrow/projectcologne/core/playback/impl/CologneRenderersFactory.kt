package com.onthecrow.projectcologne.core.playback.impl

import android.content.Context
import android.os.Handler
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegAudioRenderer
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegLibrary
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegVideoRenderer

/**
 * MediaCodec renderers first, FFmpeg ones after them: track selection takes the first renderer that
 * supports a format, so FFmpeg gets only what the device can't decode, or everything once [gate] is closed.
 */
internal class CologneRenderersFactory(
    context: Context,
    gate: HardwareCodecGate,
) : DefaultRenderersFactory(context) {

    init {
        setMediaCodecSelector(gate)
        // Another MediaCodec decoder of the device, if the first one fails to start.
        setEnableDecoderFallback(true)
        // Media3's own extension renderers aren't in the app.
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        super.buildVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        )
        if (FfmpegLibrary.isAvailable) {
            out += FfmpegVideoRenderer(
                allowedVideoJoiningTimeMs,
                eventHandler,
                eventListener,
                MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
            )
        }
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )
        if (FfmpegLibrary.isAvailable) {
            out += FfmpegAudioRenderer(eventHandler, eventListener, audioSink)
        }
    }
}
