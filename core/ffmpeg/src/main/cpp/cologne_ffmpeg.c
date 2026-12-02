// JNI layer over FFmpeg for :core:ffmpeg: an audio decoder, a video decoder that draws to a Surface and
// a demuxer that reads from a file descriptor. One instance of each is used from one thread at a time,
// except the video decoder: decoding and drawing run on different threads and touch different fields.

#include <jni.h>
#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/stat.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#include <libavcodec/avcodec.h>
#include <libavcodec/bsf.h>
#include <libavformat/avformat.h>
#include <libavutil/avstring.h>
#include <libavutil/channel_layout.h>
#include <libavutil/display.h>
#include <libavutil/imgutils.h>
#include <libavutil/opt.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>

#define TAG "CologneFfmpeg"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

#define JNI_NAME(cls, name) Java_com_onthecrow_projectcologne_core_ffmpeg_##cls##_##name

// Indices of the codec parameters array; mirrors CodecParams.kt.
enum {
    PARAM_SAMPLE_RATE = 0,
    PARAM_CHANNELS,
    PARAM_BITRATE,
    PARAM_BLOCK_ALIGN,
    PARAM_BITS_PER_CODED_SAMPLE,
    PARAM_CODEC_TAG,
    PARAM_WIDTH,
    PARAM_HEIGHT,
    PARAM_FLAGS,
    PARAM_COUNT,
};

// The timestamps of the stream are decode timestamps (AVI): the decoder has to reorder them.
#define PARAM_FLAG_DTS_ONLY 1

// AudioTrack doesn't take more.
#define MAX_OUTPUT_SAMPLE_RATE 192000
#define MAX_OUTPUT_CHANNELS 8

static const char *error_string(int error) {
    static _Thread_local char buffer[AV_ERROR_MAX_STRING_SIZE];
    av_strerror(error, buffer, sizeof(buffer));
    return buffer;
}

/** The decoder for an FFmpeg codec name: a decoder of that name, or the default one of that codec. */
static const AVCodec *find_decoder(const char *name) {
    const AVCodec *codec = avcodec_find_decoder_by_name(name);
    if (codec) return codec;
    const AVCodecDescriptor *descriptor = avcodec_descriptor_get_by_name(name);
    return descriptor ? avcodec_find_decoder(descriptor->id) : NULL;
}

/** Opens a decoder from what the extractor knows about the stream. Returns NULL on failure. */
static AVCodecContext *open_decoder(JNIEnv *env, jstring codec_name, jbyteArray extradata, jintArray params_array,
                                    int threads) {
    const char *name = (*env)->GetStringUTFChars(env, codec_name, NULL);
    const AVCodec *codec = find_decoder(name);
    if (!codec) {
        LOGE("No decoder for %s", name);
        (*env)->ReleaseStringUTFChars(env, codec_name, name);
        return NULL;
    }
    (*env)->ReleaseStringUTFChars(env, codec_name, name);

    AVCodecContext *context = avcodec_alloc_context3(codec);
    if (!context) return NULL;

    jint params[PARAM_COUNT] = {0};
    jsize params_length = (*env)->GetArrayLength(env, params_array);
    (*env)->GetIntArrayRegion(env, params_array, 0, params_length < PARAM_COUNT ? params_length : PARAM_COUNT, params);

    if (codec->type == AVMEDIA_TYPE_AUDIO) {
        context->sample_rate = params[PARAM_SAMPLE_RATE];
        if (params[PARAM_CHANNELS] > 0) av_channel_layout_default(&context->ch_layout, params[PARAM_CHANNELS]);
        context->request_sample_fmt = AV_SAMPLE_FMT_S16;
    } else {
        context->width = params[PARAM_WIDTH];
        context->height = params[PARAM_HEIGHT];
        context->thread_count = threads;
        context->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
    }
    context->bit_rate = params[PARAM_BITRATE];
    context->block_align = params[PARAM_BLOCK_ALIGN];
    context->bits_per_coded_sample = params[PARAM_BITS_PER_CODED_SAMPLE];
    context->codec_tag = (unsigned int) params[PARAM_CODEC_TAG];
    context->pkt_timebase = (AVRational) {1, 1000000};
    context->err_recognition = AV_EF_IGNORE_ERR;

    if (extradata) {
        jsize size = (*env)->GetArrayLength(env, extradata);
        if (size > 0) {
            context->extradata = av_mallocz((size_t) size + AV_INPUT_BUFFER_PADDING_SIZE);
            if (!context->extradata) {
                avcodec_free_context(&context);
                return NULL;
            }
            (*env)->GetByteArrayRegion(env, extradata, 0, size, (jbyte *) context->extradata);
            context->extradata_size = size;
        }
    }

    int result = avcodec_open2(context, codec, NULL);
    if (result < 0) {
        LOGE("Can't open the %s decoder: %s", codec->name, error_string(result));
        avcodec_free_context(&context);
        return NULL;
    }
    return context;
}

/** Wraps input data in [packet]; FFmpeg needs zeroed padding after it, so the data is copied. */
static int fill_packet(JNIEnv *env, AVPacket *packet, jobject input, jint size) {
    uint8_t *data = (*env)->GetDirectBufferAddress(env, input);
    if (!data) return AVERROR(EINVAL);
    int result = av_new_packet(packet, size);
    if (result < 0) return result;
    memcpy(packet->data, data, (size_t) size);
    return 0;
}

// --- Library -------------------------------------------------------------------------------------

JNIEXPORT jboolean JNICALL
JNI_NAME(FfmpegLibrary, nativeHasDecoder)(JNIEnv *env, jobject thiz, jstring codec_name) {
    const char *name = (*env)->GetStringUTFChars(env, codec_name, NULL);
    const AVCodec *codec = find_decoder(name);
    (*env)->ReleaseStringUTFChars(env, codec_name, name);
    return codec != NULL;
}

JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegLibrary, nativeVersion)(JNIEnv *env, jobject thiz) {
    return (*env)->NewStringUTF(env, av_version_info());
}

// --- Audio decoder -------------------------------------------------------------------------------

typedef struct {
    AVCodecContext *context;
    AVPacket *packet;
    AVFrame *frame;
    SwrContext *resampler;
    // What the resampler was built for.
    enum AVSampleFormat in_format;
    int in_sample_rate;
    AVChannelLayout in_layout;
    int out_sample_rate;
    int out_channels;
    // What the decoder puts out before resampling, e.g. "fltp, 48000 Hz, 5.1(side)"; for diagnostics.
    char input_description[128];
    int input_description_changed;
    // Decoded 16-bit PCM of the last packet.
    uint8_t *output;
    int output_capacity;
    int output_size;
} AudioDecoder;

static int output_sample_rate(int sample_rate) {
    // DSD comes out of the decoder at 352.8 kHz.
    while (sample_rate > MAX_OUTPUT_SAMPLE_RATE) sample_rate /= 2;
    return sample_rate;
}

static void audio_decoder_free(AudioDecoder *decoder) {
    if (!decoder) return;
    swr_free(&decoder->resampler);
    av_channel_layout_uninit(&decoder->in_layout);
    av_frame_free(&decoder->frame);
    av_packet_free(&decoder->packet);
    avcodec_free_context(&decoder->context);
    av_free(decoder->output);
    av_free(decoder);
}

JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeInit)(JNIEnv *env, jobject thiz, jstring codec_name, jbyteArray extradata,
                                         jintArray params) {
    AudioDecoder *decoder = av_mallocz(sizeof(AudioDecoder));
    if (!decoder) return 0;
    decoder->context = open_decoder(env, codec_name, extradata, params, 1);
    decoder->packet = av_packet_alloc();
    decoder->frame = av_frame_alloc();
    if (!decoder->context || !decoder->packet || !decoder->frame) {
        audio_decoder_free(decoder);
        return 0;
    }
    decoder->in_format = AV_SAMPLE_FMT_NONE;
    // Known before the first frame for most codecs; refined when the first frame arrives.
    decoder->out_sample_rate = output_sample_rate(decoder->context->sample_rate);
    decoder->out_channels = FFMIN(decoder->context->ch_layout.nb_channels, MAX_OUTPUT_CHANNELS);
    return (jlong) (intptr_t) decoder;
}

/** (Re)builds the resampler when the frame's format differs from the one it was built for. */
static int audio_prepare_resampler(AudioDecoder *decoder, const AVFrame *frame) {
    if (decoder->resampler && decoder->in_format == frame->format &&
        decoder->in_sample_rate == frame->sample_rate &&
        av_channel_layout_compare(&decoder->in_layout, &frame->ch_layout) == 0) {
        return 0;
    }
    swr_free(&decoder->resampler);
    av_channel_layout_uninit(&decoder->in_layout);

    AVChannelLayout in_layout = {0};
    if (frame->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC) {
        av_channel_layout_default(&in_layout, frame->ch_layout.nb_channels);
    } else {
        av_channel_layout_copy(&in_layout, &frame->ch_layout);
    }
    AVChannelLayout out_layout = {0};
    av_channel_layout_default(&out_layout, FFMIN(in_layout.nb_channels, MAX_OUTPUT_CHANNELS));
    int out_sample_rate = output_sample_rate(frame->sample_rate);

    int result = swr_alloc_set_opts2(&decoder->resampler, &out_layout, AV_SAMPLE_FMT_S16, out_sample_rate,
                                     &in_layout, frame->format, frame->sample_rate, 0, NULL);
    if (result >= 0) result = swr_init(decoder->resampler);
    av_channel_layout_uninit(&in_layout);
    if (result < 0) {
        LOGE("Can't set up the resampler: %s", error_string(result));
        swr_free(&decoder->resampler);
        av_channel_layout_uninit(&out_layout);
        return result;
    }
    decoder->in_format = frame->format;
    decoder->in_sample_rate = frame->sample_rate;
    av_channel_layout_copy(&decoder->in_layout, &frame->ch_layout);
    decoder->out_sample_rate = out_sample_rate;
    decoder->out_channels = out_layout.nb_channels;
    av_channel_layout_uninit(&out_layout);

    char layout[64] = "?";
    av_channel_layout_describe(&decoder->in_layout, layout, sizeof(layout));
    const char *sample_format = av_get_sample_fmt_name(frame->format);
    snprintf(decoder->input_description, sizeof(decoder->input_description), "%s, %d Hz, %s",
             sample_format ? sample_format : "?", frame->sample_rate, layout);
    decoder->input_description_changed = 1;
    return 0;
}

/**
 * Decodes one packet into the decoder's own PCM buffer. Returns its size in bytes (zero when the packet
 * gave no audio or was damaged) or a negative AVERROR when the decoder can't go on.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeDecode)(JNIEnv *env, jobject thiz, jlong handle, jobject input, jint size) {
    AudioDecoder *decoder = (AudioDecoder *) (intptr_t) handle;
    decoder->output_size = 0;

    int result = fill_packet(env, decoder->packet, input, size);
    if (result < 0) return result;
    result = avcodec_send_packet(decoder->context, decoder->packet);
    av_packet_unref(decoder->packet);
    if (result < 0 && result != AVERROR(EAGAIN)) {
        // A damaged packet: skip it.
        LOGW("Audio packet skipped: %s", error_string(result));
        return 0;
    }

    while ((result = avcodec_receive_frame(decoder->context, decoder->frame)) >= 0) {
        AVFrame *frame = decoder->frame;
        result = audio_prepare_resampler(decoder, frame);
        if (result < 0) {
            av_frame_unref(frame);
            return result;
        }
        int bytes_per_sample = 2 * decoder->out_channels;
        int max_samples = swr_get_out_samples(decoder->resampler, frame->nb_samples);
        int needed = decoder->output_size + max_samples * bytes_per_sample;
        if (needed > decoder->output_capacity) {
            uint8_t *grown = av_realloc(decoder->output, (size_t) needed);
            if (!grown) {
                av_frame_unref(frame);
                return AVERROR(ENOMEM);
            }
            decoder->output = grown;
            decoder->output_capacity = needed;
        }
        uint8_t *out = decoder->output + decoder->output_size;
        int samples = swr_convert(decoder->resampler, &out, max_samples,
                                  (const uint8_t **) frame->extended_data, frame->nb_samples);
        av_frame_unref(frame);
        if (samples < 0) {
            LOGE("Resampling failed: %s", error_string(samples));
            return samples;
        }
        decoder->output_size += samples * bytes_per_sample;
    }
    return decoder->output_size;
}

/** Copies the PCM of the last [nativeDecode] into [output], a direct buffer at least that large. */
JNIEXPORT void JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeGetOutput)(JNIEnv *env, jobject thiz, jlong handle, jobject output) {
    AudioDecoder *decoder = (AudioDecoder *) (intptr_t) handle;
    uint8_t *data = (*env)->GetDirectBufferAddress(env, output);
    if (data && (*env)->GetDirectBufferCapacity(env, output) >= decoder->output_size) {
        memcpy(data, decoder->output, (size_t) decoder->output_size);
    }
}

JNIEXPORT jint JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeGetChannelCount)(JNIEnv *env, jobject thiz, jlong handle) {
    return ((AudioDecoder *) (intptr_t) handle)->out_channels;
}

JNIEXPORT jint JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeGetSampleRate)(JNIEnv *env, jobject thiz, jlong handle) {
    return ((AudioDecoder *) (intptr_t) handle)->out_sample_rate;
}

/** The decoder's own output format when it changed since the last call, else null. */
JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeConsumeInputFormat)(JNIEnv *env, jobject thiz, jlong handle) {
    AudioDecoder *decoder = (AudioDecoder *) (intptr_t) handle;
    if (!decoder->input_description_changed) return NULL;
    decoder->input_description_changed = 0;
    return (*env)->NewStringUTF(env, decoder->input_description);
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeFlush)(JNIEnv *env, jobject thiz, jlong handle) {
    AudioDecoder *decoder = (AudioDecoder *) (intptr_t) handle;
    avcodec_flush_buffers(decoder->context);
    // Drops what the resampler has buffered.
    swr_free(&decoder->resampler);
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegAudioDecoder, nativeRelease)(JNIEnv *env, jobject thiz, jlong handle) {
    audio_decoder_free((AudioDecoder *) (intptr_t) handle);
}

// --- Video decoder -------------------------------------------------------------------------------

typedef struct {
    // Decoder thread.
    AVCodecContext *context;
    AVPacket *packet;
    AVFrame *frame;
    int dts_only;
    // One frame per output buffer of the Java decoder. A slot belongs to the decoder thread until its
    // buffer is handed to the renderer, and to the renderer until the buffer is released.
    AVFrame **slots;
    int slot_count;
    // Renderer thread.
    struct SwsContext *scaler;
    ANativeWindow *window;
    jobject surface;
    int window_width;
    int window_height;
    // ANATIVEWINDOW_TRANSFORM_* the window currently has.
    int window_transform;
} VideoDecoder;

static void video_release_window(JNIEnv *env, VideoDecoder *decoder) {
    if (decoder->window) ANativeWindow_release(decoder->window);
    if (decoder->surface) (*env)->DeleteGlobalRef(env, decoder->surface);
    decoder->window = NULL;
    decoder->surface = NULL;
    decoder->window_width = 0;
    decoder->window_height = 0;
    decoder->window_transform = 0;
}

static void video_decoder_free(JNIEnv *env, VideoDecoder *decoder) {
    if (!decoder) return;
    video_release_window(env, decoder);
    sws_freeContext(decoder->scaler);
    if (decoder->slots) {
        for (int i = 0; i < decoder->slot_count; i++) av_frame_free(&decoder->slots[i]);
        av_free(decoder->slots);
    }
    av_frame_free(&decoder->frame);
    av_packet_free(&decoder->packet);
    avcodec_free_context(&decoder->context);
    av_free(decoder);
}

JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegVideoDecoder, nativeInit)(JNIEnv *env, jobject thiz, jstring codec_name, jbyteArray extradata,
                                         jintArray params, jint threads, jint slot_count) {
    VideoDecoder *decoder = av_mallocz(sizeof(VideoDecoder));
    if (!decoder) return 0;
    decoder->context = open_decoder(env, codec_name, extradata, params, threads);
    decoder->packet = av_packet_alloc();
    decoder->frame = av_frame_alloc();
    decoder->slots = av_calloc((size_t) slot_count, sizeof(AVFrame *));
    int ok = decoder->context && decoder->packet && decoder->frame && decoder->slots;
    if (ok) {
        decoder->slot_count = slot_count;
        for (int i = 0; i < slot_count; i++) {
            decoder->slots[i] = av_frame_alloc();
            ok = ok && decoder->slots[i];
        }
    }
    if (!ok) {
        video_decoder_free(env, decoder);
        return 0;
    }
    jint flags = 0;
    if ((*env)->GetArrayLength(env, params) > PARAM_FLAGS) {
        (*env)->GetIntArrayRegion(env, params, PARAM_FLAGS, 1, &flags);
    }
    decoder->dts_only = (flags & PARAM_FLAG_DTS_ONLY) != 0;
    return (jlong) (intptr_t) decoder;
}

/**
 * Decodes one packet. Returns 0 when a frame went to [slot] ([info] gets width, height, the pixel aspect
 * ratio as two ints and the AVPixelFormat; [time] the frame's timestamp), 1 when the decoder gave no frame for this packet
 * and a negative AVERROR when it can't go on.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegVideoDecoder, nativeDecode)(JNIEnv *env, jobject thiz, jlong handle, jobject input, jint size,
                                           jlong time_us, jint slot, jintArray info, jlongArray time) {
    VideoDecoder *decoder = (VideoDecoder *) (intptr_t) handle;
    if (slot < 0 || slot >= decoder->slot_count) return AVERROR(EINVAL);

    int result = fill_packet(env, decoder->packet, input, size);
    if (result < 0) return result;
    // With decode timestamps only, the decoder derives presentation times from the order of its output.
    decoder->packet->pts = decoder->dts_only ? AV_NOPTS_VALUE : time_us;
    decoder->packet->dts = decoder->dts_only ? time_us : AV_NOPTS_VALUE;

    result = avcodec_send_packet(decoder->context, decoder->packet);
    if (result == AVERROR(EAGAIN)) {
        // The decoder is full: one frame is dropped to make room. One packet in, one frame out is the
        // contract of the Java side.
        if (avcodec_receive_frame(decoder->context, decoder->frame) >= 0) av_frame_unref(decoder->frame);
        result = avcodec_send_packet(decoder->context, decoder->packet);
    }
    av_packet_unref(decoder->packet);
    if (result < 0) {
        // A damaged packet: skip it.
        LOGW("Video packet skipped: %s", error_string(result));
        return 1;
    }

    result = avcodec_receive_frame(decoder->context, decoder->frame);
    if (result == AVERROR(EAGAIN) || result == AVERROR_EOF) return 1;
    if (result < 0) {
        LOGW("Video frame skipped: %s", error_string(result));
        return 1;
    }

    AVFrame *frame = decoder->slots[slot];
    av_frame_unref(frame);
    av_frame_move_ref(frame, decoder->frame);

    AVRational ratio = frame->sample_aspect_ratio;
    if (ratio.num <= 0 || ratio.den <= 0) ratio = (AVRational) {1, 1};
    jint frame_info[5] = {frame->width, frame->height, ratio.num, ratio.den, frame->format};
    (*env)->SetIntArrayRegion(env, info, 0, 5, frame_info);
    jlong frame_time = frame->best_effort_timestamp != AV_NOPTS_VALUE ? frame->best_effort_timestamp : time_us;
    (*env)->SetLongArrayRegion(env, time, 0, 1, &frame_time);
    return 0;
}

static int video_colorspace(const AVFrame *frame) {
    switch (frame->colorspace) {
        case AVCOL_SPC_BT709: return SWS_CS_ITU709;
        case AVCOL_SPC_BT470BG:
        case AVCOL_SPC_SMPTE170M: return SWS_CS_ITU601;
        case AVCOL_SPC_SMPTE240M: return SWS_CS_SMPTE240M;
        case AVCOL_SPC_BT2020_NCL:
        case AVCOL_SPC_BT2020_CL: return SWS_CS_BT2020;
        // Untagged: HD is BT.709 by convention, SD is BT.601.
        default: return frame->height >= 720 ? SWS_CS_ITU709 : SWS_CS_ITU601;
    }
}

/**
 * Draws the frame of [slot] to [surface], converted to RGBA on the CPU. Returns 0 or a negative AVERROR.
 * Slow next to a GL shader, but takes every pixel format the decoders produce. [transform] is an
 * ANATIVEWINDOW_TRANSFORM_* the compositor applies to the buffer: the video's rotation, at no CPU cost.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegVideoDecoder, nativeRender)(JNIEnv *env, jobject thiz, jlong handle, jint slot, jobject surface,
                                           jint transform) {
    VideoDecoder *decoder = (VideoDecoder *) (intptr_t) handle;
    if (slot < 0 || slot >= decoder->slot_count) return AVERROR(EINVAL);
    AVFrame *frame = decoder->slots[slot];
    if (!frame->data[0] || frame->width <= 0 || frame->height <= 0) return AVERROR(EINVAL);

    if (!decoder->surface || !(*env)->IsSameObject(env, decoder->surface, surface)) {
        video_release_window(env, decoder);
        decoder->window = ANativeWindow_fromSurface(env, surface);
        if (!decoder->window) return AVERROR(EINVAL);
        decoder->surface = (*env)->NewGlobalRef(env, surface);
    }
    if (decoder->window_transform != transform) {
        if (ANativeWindow_setBuffersTransform(decoder->window, transform) != 0) return AVERROR(EINVAL);
        decoder->window_transform = transform;
    }
    if (decoder->window_width != frame->width || decoder->window_height != frame->height) {
        if (ANativeWindow_setBuffersGeometry(decoder->window, frame->width, frame->height,
                                             WINDOW_FORMAT_RGBA_8888) != 0) {
            return AVERROR(EINVAL);
        }
        decoder->window_width = frame->width;
        decoder->window_height = frame->height;
    }

    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(decoder->window, &buffer, NULL) != 0) {
        // The surface is gone or belongs to someone else; the next surface gets a fresh window.
        video_release_window(env, decoder);
        return AVERROR(EIO);
    }

    struct SwsContext *previous = decoder->scaler;
    decoder->scaler = sws_getCachedContext(decoder->scaler, frame->width, frame->height, frame->format,
                                           buffer.width, buffer.height, AV_PIX_FMT_RGBA,
                                           SWS_FAST_BILINEAR, NULL, NULL, NULL);
    int result = 0;
    if (!decoder->scaler) {
        result = AVERROR(EINVAL);
    } else {
        if (decoder->scaler != previous) {
            int full_range = frame->color_range == AVCOL_RANGE_JPEG;
            sws_setColorspaceDetails(decoder->scaler, sws_getCoefficients(video_colorspace(frame)), full_range,
                                     sws_getCoefficients(SWS_CS_DEFAULT), 1, 0, 1 << 16, 1 << 16);
        }
        uint8_t *planes[4] = {buffer.bits, NULL, NULL, NULL};
        int strides[4] = {buffer.stride * 4, 0, 0, 0};
        sws_scale(decoder->scaler, (const uint8_t *const *) frame->data, frame->linesize, 0, frame->height,
                  planes, strides);
    }
    ANativeWindow_unlockAndPost(decoder->window);
    return result;
}

JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegVideoDecoder, nativePixelFormatName)(JNIEnv *env, jobject thiz, jint format) {
    const char *name = av_get_pix_fmt_name((enum AVPixelFormat) format);
    return (*env)->NewStringUTF(env, name ? name : "?");
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegVideoDecoder, nativeFlush)(JNIEnv *env, jobject thiz, jlong handle) {
    avcodec_flush_buffers(((VideoDecoder *) (intptr_t) handle)->context);
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegVideoDecoder, nativeRelease)(JNIEnv *env, jobject thiz, jlong handle) {
    video_decoder_free(env, (VideoDecoder *) (intptr_t) handle);
}

// --- Demuxer -------------------------------------------------------------------------------------

#define IO_BUFFER_SIZE (64 * 1024)

// Indices of a track's info array; mirrors FfmpegDemuxer.kt.
enum {
    TRACK_TYPE = 0,
    TRACK_WIDTH,
    TRACK_HEIGHT,
    TRACK_ROTATION,
    TRACK_ASPECT_NUM,
    TRACK_ASPECT_DEN,
    TRACK_FRAME_RATE_MILLI,
    TRACK_SAMPLE_RATE,
    TRACK_CHANNELS,
    TRACK_BITRATE,
    TRACK_BLOCK_ALIGN,
    TRACK_BITS_PER_CODED_SAMPLE,
    TRACK_CODEC_TAG,
    TRACK_IS_DEFAULT,
    TRACK_ANNEX_B,
    TRACK_INFO_COUNT,
};

#define TRACK_TYPE_VIDEO 1
#define TRACK_TYPE_AUDIO 2

typedef struct {
    int fd;
    int64_t position;
    AVIOContext *io;
    AVFormatContext *format;
    AVPacket *packet;
    // Track index of each stream, -1 for the streams that aren't read.
    int *track_of_stream;
    int *stream_of_track;
    int track_count;
    // Annex B converters of the H.264/HEVC streams that need one, by stream.
    AVBSFContext **filters;
    // Last timestamp of each stream, for packets that come without one.
    int64_t *last_time_us;
    int64_t start_time_us;
} Demuxer;

static int io_read(void *opaque, uint8_t *buffer, int size) {
    Demuxer *demuxer = opaque;
    ssize_t count;
    do {
        count = pread(demuxer->fd, buffer, (size_t) size, demuxer->position);
    } while (count < 0 && errno == EINTR);
    if (count < 0) return AVERROR(errno);
    if (count == 0) return AVERROR_EOF;
    demuxer->position += count;
    return (int) count;
}

static int64_t io_seek(void *opaque, int64_t offset, int whence) {
    Demuxer *demuxer = opaque;
    struct stat info;
    switch (whence & ~AVSEEK_FORCE) {
        case AVSEEK_SIZE:
            return fstat(demuxer->fd, &info) == 0 ? info.st_size : AVERROR(errno);
        case SEEK_SET:
            demuxer->position = offset;
            break;
        case SEEK_CUR:
            demuxer->position += offset;
            break;
        case SEEK_END:
            if (fstat(demuxer->fd, &info) != 0) return AVERROR(errno);
            demuxer->position = info.st_size + offset;
            break;
        default:
            return AVERROR(EINVAL);
    }
    return demuxer->position;
}

static void demuxer_free(Demuxer *demuxer) {
    if (!demuxer) return;
    if (demuxer->filters && demuxer->format) {
        for (unsigned i = 0; i < demuxer->format->nb_streams; i++) av_bsf_free(&demuxer->filters[i]);
    }
    av_free(demuxer->filters);
    av_free(demuxer->track_of_stream);
    av_free(demuxer->stream_of_track);
    av_free(demuxer->last_time_us);
    av_packet_free(&demuxer->packet);
    avformat_close_input(&demuxer->format);
    if (demuxer->io) {
        av_freep(&demuxer->io->buffer);
        avio_context_free(&demuxer->io);
    }
    if (demuxer->fd >= 0) close(demuxer->fd);
    av_free(demuxer);
}

/** H.264 and HEVC from MP4-like containers carry length-prefixed NAL units; MediaCodec wants start codes. */
static int demuxer_add_annex_b_filter(Demuxer *demuxer, AVStream *stream) {
    const AVCodecParameters *parameters = stream->codecpar;
    const char *name = parameters->codec_id == AV_CODEC_ID_H264 ? "h264_mp4toannexb"
                     : parameters->codec_id == AV_CODEC_ID_HEVC ? "hevc_mp4toannexb" : NULL;
    // The first byte of avcC/hvcC is its version, 1; Annex B starts with zeros.
    if (!name || parameters->extradata_size < 4 || parameters->extradata[0] != 1) return 0;
    const AVBitStreamFilter *filter = av_bsf_get_by_name(name);
    if (!filter) return 0;

    AVBSFContext *context = NULL;
    int result = av_bsf_alloc(filter, &context);
    if (result < 0) return result;
    result = avcodec_parameters_copy(context->par_in, parameters);
    context->time_base_in = stream->time_base;
    if (result >= 0) result = av_bsf_init(context);
    if (result < 0) {
        av_bsf_free(&context);
        return result;
    }
    demuxer->filters[stream->index] = context;
    return 0;
}

/** Is [stream] one the demuxer passes on: video other than cover art, or audio. */
static int is_playable_stream(const AVStream *stream) {
    enum AVMediaType type = stream->codecpar->codec_type;
    int is_cover = (stream->disposition & AV_DISPOSITION_ATTACHED_PIC) != 0;
    return (type == AVMEDIA_TYPE_VIDEO && !is_cover) || type == AVMEDIA_TYPE_AUDIO;
}

/**
 * Allocates a demuxer over [fd], which it owns from now on, and opens the container's header. Returns
 * NULL when FFmpeg doesn't know the format.
 */
static Demuxer *demuxer_open_header(JNIEnv *env, jint fd, jstring name) {
    Demuxer *demuxer = av_mallocz(sizeof(Demuxer));
    if (!demuxer) {
        close(fd);
        return NULL;
    }
    demuxer->fd = fd;

    uint8_t *io_buffer = av_malloc(IO_BUFFER_SIZE);
    demuxer->io = io_buffer ? avio_alloc_context(io_buffer, IO_BUFFER_SIZE, 0, demuxer, io_read, NULL, io_seek) : NULL;
    demuxer->format = avformat_alloc_context();
    demuxer->packet = av_packet_alloc();
    if (!demuxer->io || !demuxer->format || !demuxer->packet) {
        if (!demuxer->io) av_free(io_buffer);
        demuxer_free(demuxer);
        return NULL;
    }
    demuxer->format->pb = demuxer->io;
    demuxer->format->flags |= AVFMT_FLAG_CUSTOM_IO;

    const char *file_name = name ? (*env)->GetStringUTFChars(env, name, NULL) : NULL;
    int result = avformat_open_input(&demuxer->format, file_name, NULL, NULL);
    if (file_name) (*env)->ReleaseStringUTFChars(env, name, file_name);
    if (result < 0) {
        // avformat_open_input() frees the context on failure.
        LOGW("Not a known format: %s", error_string(result));
        demuxer_free(demuxer);
        return NULL;
    }
    return demuxer;
}

/**
 * The number of video and audio streams FFmpeg has a decoder for, from the container's header alone:
 * cheap enough to check what another extractor left out. -1 when FFmpeg doesn't know the format.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegDemuxer, nativeCountTracks)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return -1;
    int count = 0;
    for (unsigned i = 0; i < demuxer->format->nb_streams; i++) {
        const AVStream *stream = demuxer->format->streams[i];
        if (is_playable_stream(stream) && avcodec_find_decoder(stream->codecpar->codec_id)) count++;
    }
    demuxer_free(demuxer);
    return count;
}

/**
 * Opens the media behind [fd], which the demuxer owns from now on, and reads its streams. [name] is
 * the file name: its extension helps to tell the formats apart. Returns 0 when FFmpeg doesn't know
 * the format.
 */
JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegDemuxer, nativeOpen)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return 0;
    int result = avformat_find_stream_info(demuxer->format, NULL);
    if (result < 0) {
        LOGW("No stream info: %s", error_string(result));
        demuxer_free(demuxer);
        return 0;
    }

    unsigned stream_count = demuxer->format->nb_streams;
    demuxer->track_of_stream = av_calloc(stream_count + 1, sizeof(int));
    demuxer->stream_of_track = av_calloc(stream_count + 1, sizeof(int));
    demuxer->filters = av_calloc(stream_count + 1, sizeof(AVBSFContext *));
    demuxer->last_time_us = av_calloc(stream_count + 1, sizeof(int64_t));
    if (!demuxer->track_of_stream || !demuxer->stream_of_track || !demuxer->filters || !demuxer->last_time_us) {
        demuxer_free(demuxer);
        return 0;
    }
    for (unsigned i = 0; i < stream_count; i++) {
        AVStream *stream = demuxer->format->streams[i];
        if (is_playable_stream(stream)) {
            demuxer->track_of_stream[i] = demuxer->track_count;
            demuxer->stream_of_track[demuxer->track_count] = (int) i;
            demuxer->track_count++;
            if (demuxer_add_annex_b_filter(demuxer, stream) < 0) LOGW("No Annex B filter for stream %u", i);
        } else {
            demuxer->track_of_stream[i] = -1;
            stream->discard = AVDISCARD_ALL;
        }
    }
    demuxer->start_time_us = demuxer->format->start_time != AV_NOPTS_VALUE ? demuxer->format->start_time : 0;
    return (jlong) (intptr_t) demuxer;
}

JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetFormatName)(JNIEnv *env, jobject thiz, jlong handle) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    return (*env)->NewStringUTF(env, demuxer->format->iformat->name);
}

/** Duration in microseconds, or a negative value when unknown. */
JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetDurationUs)(JNIEnv *env, jobject thiz, jlong handle) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    return demuxer->format->duration != AV_NOPTS_VALUE && demuxer->format->duration > 0 ? demuxer->format->duration : -1;
}

JNIEXPORT jboolean JNICALL
JNI_NAME(FfmpegDemuxer, nativeIsSeekable)(JNIEnv *env, jobject thiz, jlong handle) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    return (demuxer->format->ctx_flags & AVFMTCTX_UNSEEKABLE) == 0;
}

JNIEXPORT jint JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetTrackCount)(JNIEnv *env, jobject thiz, jlong handle) {
    return ((Demuxer *) (intptr_t) handle)->track_count;
}

static AVStream *demuxer_track_stream(Demuxer *demuxer, int track) {
    if (track < 0 || track >= demuxer->track_count) return NULL;
    return demuxer->format->streams[demuxer->stream_of_track[track]];
}

static int stream_rotation(const AVStream *stream) {
    const AVPacketSideData *side_data = av_packet_side_data_get(
            stream->codecpar->coded_side_data, stream->codecpar->nb_coded_side_data, AV_PKT_DATA_DISPLAYMATRIX);
    if (!side_data || side_data->size < 9 * sizeof(int32_t)) return 0;
    // The matrix turns counter-clockwise, Android counts clockwise.
    double degrees = -av_display_rotation_get((const int32_t *) side_data->data);
    int rotation = (int) (degrees < 0 ? degrees - 0.5 : degrees + 0.5);
    rotation = ((rotation % 360) + 360) % 360;
    return rotation % 90 == 0 ? rotation : 0;
}

JNIEXPORT jintArray JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetTrackInfo)(JNIEnv *env, jobject thiz, jlong handle, jint track) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    AVStream *stream = demuxer_track_stream(demuxer, track);
    if (!stream) return NULL;
    const AVCodecParameters *parameters = stream->codecpar;

    jint info[TRACK_INFO_COUNT] = {0};
    info[TRACK_TYPE] = parameters->codec_type == AVMEDIA_TYPE_VIDEO ? TRACK_TYPE_VIDEO : TRACK_TYPE_AUDIO;
    info[TRACK_WIDTH] = parameters->width;
    info[TRACK_HEIGHT] = parameters->height;
    info[TRACK_ROTATION] = stream_rotation(stream);
    AVRational aspect = av_guess_sample_aspect_ratio(demuxer->format, stream, NULL);
    info[TRACK_ASPECT_NUM] = aspect.num > 0 && aspect.den > 0 ? aspect.num : 1;
    info[TRACK_ASPECT_DEN] = aspect.num > 0 && aspect.den > 0 ? aspect.den : 1;
    AVRational frame_rate = av_guess_frame_rate(demuxer->format, stream, NULL);
    info[TRACK_FRAME_RATE_MILLI] = frame_rate.num > 0 && frame_rate.den > 0
                                   ? (jint) av_rescale(1000, frame_rate.num, frame_rate.den) : 0;
    info[TRACK_SAMPLE_RATE] = parameters->sample_rate;
    info[TRACK_CHANNELS] = parameters->ch_layout.nb_channels;
    info[TRACK_BITRATE] = parameters->bit_rate > 0 && parameters->bit_rate <= INT32_MAX ? (jint) parameters->bit_rate : 0;
    info[TRACK_BLOCK_ALIGN] = parameters->block_align;
    info[TRACK_BITS_PER_CODED_SAMPLE] = parameters->bits_per_coded_sample;
    info[TRACK_CODEC_TAG] = (jint) parameters->codec_tag;
    info[TRACK_IS_DEFAULT] = (stream->disposition & AV_DISPOSITION_DEFAULT) != 0;
    info[TRACK_ANNEX_B] = demuxer->filters[stream->index] != NULL;

    jintArray result = (*env)->NewIntArray(env, TRACK_INFO_COUNT);
    if (result) (*env)->SetIntArrayRegion(env, result, 0, TRACK_INFO_COUNT, info);
    return result;
}

/** FFmpeg's name of the track's codec, e.g. `wmv3`. */
JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetTrackCodec)(JNIEnv *env, jobject thiz, jlong handle, jint track) {
    AVStream *stream = demuxer_track_stream((Demuxer *) (intptr_t) handle, track);
    return stream ? (*env)->NewStringUTF(env, avcodec_get_name(stream->codecpar->codec_id)) : NULL;
}

JNIEXPORT jstring JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetTrackLanguage)(JNIEnv *env, jobject thiz, jlong handle, jint track) {
    AVStream *stream = demuxer_track_stream((Demuxer *) (intptr_t) handle, track);
    const AVDictionaryEntry *entry = stream ? av_dict_get(stream->metadata, "language", NULL, 0) : NULL;
    return entry ? (*env)->NewStringUTF(env, entry->value) : NULL;
}

/** The codec's out-of-band data; for a stream converted to Annex B, the parameter sets with start codes. */
JNIEXPORT jbyteArray JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetTrackExtradata)(JNIEnv *env, jobject thiz, jlong handle, jint track) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    AVStream *stream = demuxer_track_stream(demuxer, track);
    if (!stream) return NULL;
    const AVBSFContext *filter = demuxer->filters[stream->index];
    const AVCodecParameters *parameters = filter ? filter->par_out : stream->codecpar;
    if (!parameters->extradata || parameters->extradata_size <= 0) return NULL;
    jbyteArray result = (*env)->NewByteArray(env, parameters->extradata_size);
    if (result) {
        (*env)->SetByteArrayRegion(env, result, 0, parameters->extradata_size, (const jbyte *) parameters->extradata);
    }
    return result;
}

/**
 * Reads the next packet of a track and keeps it until the next call. [info] gets the track, the size,
 * the time in microseconds and 1 for a key frame. Returns 0, 1 at the end of the media or a negative
 * AVERROR.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegDemuxer, nativeReadPacket)(JNIEnv *env, jobject thiz, jlong handle, jlongArray info) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    AVPacket *packet = demuxer->packet;
    for (;;) {
        av_packet_unref(packet);
        int result = av_read_frame(demuxer->format, packet);
        if (result == AVERROR_EOF) return 1;
        if (result < 0) {
            LOGE("Read failed: %s", error_string(result));
            return result;
        }
        int stream_index = packet->stream_index;
        if (stream_index < 0 || (unsigned) stream_index >= demuxer->format->nb_streams) continue;
        int track = demuxer->track_of_stream[stream_index];
        if (track < 0) continue;
        AVStream *stream = demuxer->format->streams[stream_index];

        AVBSFContext *filter = demuxer->filters[stream_index];
        if (filter) {
            result = av_bsf_send_packet(filter, packet);
            if (result >= 0) result = av_bsf_receive_packet(filter, packet);
            if (result == AVERROR(EAGAIN)) continue;
            if (result < 0) {
                LOGW("Annex B conversion failed: %s", error_string(result));
                av_bsf_flush(filter);
                continue;
            }
        }
        if (packet->size <= 0) continue;

        int64_t timestamp = packet->pts != AV_NOPTS_VALUE ? packet->pts : packet->dts;
        int64_t time_us;
        if (timestamp != AV_NOPTS_VALUE) {
            time_us = av_rescale_q(timestamp, stream->time_base, AV_TIME_BASE_Q) - demuxer->start_time_us;
        } else {
            time_us = demuxer->last_time_us[stream_index];
        }
        demuxer->last_time_us[stream_index] =
                time_us + (packet->duration > 0 ? av_rescale_q(packet->duration, stream->time_base, AV_TIME_BASE_Q) : 0);

        int is_audio = stream->codecpar->codec_type == AVMEDIA_TYPE_AUDIO;
        jlong packet_info[4] = {track, packet->size, time_us, is_audio || (packet->flags & AV_PKT_FLAG_KEY) ? 1 : 0};
        (*env)->SetLongArrayRegion(env, info, 0, 4, packet_info);
        return 0;
    }
}

/** Copies the packet of the last [nativeReadPacket] into [output], at least as large as its size. */
JNIEXPORT void JNICALL
JNI_NAME(FfmpegDemuxer, nativeGetPacketData)(JNIEnv *env, jobject thiz, jlong handle, jbyteArray output) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    if (demuxer->packet->size > 0 && (*env)->GetArrayLength(env, output) >= demuxer->packet->size) {
        (*env)->SetByteArrayRegion(env, output, 0, demuxer->packet->size, (const jbyte *) demuxer->packet->data);
    }
}

/** Moves to the key frame at or before [time_us]. Returns 0 or a negative AVERROR. */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegDemuxer, nativeSeek)(JNIEnv *env, jobject thiz, jlong handle, jlong time_us) {
    Demuxer *demuxer = (Demuxer *) (intptr_t) handle;
    int64_t target = time_us + demuxer->start_time_us;
    int result = av_seek_frame(demuxer->format, -1, target, AVSEEK_FLAG_BACKWARD);
    if (result < 0) result = avformat_seek_file(demuxer->format, -1, INT64_MIN, target, INT64_MAX, 0);
    if (result < 0) {
        LOGW("Seek to %lld failed: %s", (long long) time_us, error_string(result));
        return result;
    }
    av_packet_unref(demuxer->packet);
    for (unsigned i = 0; i < demuxer->format->nb_streams; i++) {
        if (demuxer->filters[i]) av_bsf_flush(demuxer->filters[i]);
        demuxer->last_time_us[i] = time_us;
    }
    return 0;
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegDemuxer, nativeClose)(JNIEnv *env, jobject thiz, jlong handle) {
    demuxer_free((Demuxer *) (intptr_t) handle);
}

// --- Frame grabber -------------------------------------------------------------------------------
//
// Still frames of a video for the seek bar's filmstrip: the key frame at or before a moment, scaled into a
// bitmap. Only key frames are decoded, so a frame costs one picture's decoding however long the GOP is.

#include <android/bitmap.h>

// Packets of the video stream to read after a seek before giving up on a frame.
#define GRABBER_MAX_PACKETS 4096

typedef struct {
    Demuxer *demuxer;
    int stream;
    AVCodecContext *codec;
    AVFrame *frame;
    struct SwsContext *scaler;
    int64_t start_time;
} FrameGrabber;

static void grabber_free(FrameGrabber *grabber) {
    if (!grabber) return;
    sws_freeContext(grabber->scaler);
    av_frame_free(&grabber->frame);
    avcodec_free_context(&grabber->codec);
    demuxer_free(grabber->demuxer);
    av_free(grabber);
}

/** The video stream to show: the default one, else the first, never cover art; -1 when there is none. */
static int grabber_pick_stream(const AVFormatContext *format) {
    int first = -1;
    for (unsigned i = 0; i < format->nb_streams; i++) {
        const AVStream *stream = format->streams[i];
        if (stream->codecpar->codec_type != AVMEDIA_TYPE_VIDEO) continue;
        if (stream->disposition & AV_DISPOSITION_ATTACHED_PIC) continue;
        if (!avcodec_find_decoder(stream->codecpar->codec_id)) continue;
        if (stream->disposition & AV_DISPOSITION_DEFAULT) return (int) i;
        if (first < 0) first = (int) i;
    }
    return first;
}

/**
 * Opens the video behind [fd], which the grabber owns from now on. Returns 0 when FFmpeg doesn't know the
 * format or the media has no video it can decode.
 */
JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegFrameGrabber, nativeOpen)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    FrameGrabber *grabber = av_mallocz(sizeof(FrameGrabber));
    if (!grabber) {
        close(fd);
        return 0;
    }
    grabber->demuxer = demuxer_open_header(env, fd, name);
    if (!grabber->demuxer) {
        grabber_free(grabber);
        return 0;
    }
    AVFormatContext *format = grabber->demuxer->format;
    int result = avformat_find_stream_info(format, NULL);
    if (result < 0) LOGW("Grabber: no stream info: %s", error_string(result));
    grabber->stream = grabber_pick_stream(format);
    if (grabber->stream < 0) {
        grabber_free(grabber);
        return 0;
    }
    for (unsigned i = 0; i < format->nb_streams; i++) {
        if ((int) i != grabber->stream) format->streams[i]->discard = AVDISCARD_ALL;
    }
    AVStream *stream = format->streams[grabber->stream];
    grabber->start_time = stream->start_time != AV_NOPTS_VALUE ? stream->start_time : 0;

    const AVCodec *codec = avcodec_find_decoder(stream->codecpar->codec_id);
    grabber->codec = avcodec_alloc_context3(codec);
    grabber->frame = av_frame_alloc();
    if (!grabber->codec || !grabber->frame
        || avcodec_parameters_to_context(grabber->codec, stream->codecpar) < 0) {
        grabber_free(grabber);
        return 0;
    }
    grabber->codec->pkt_timebase = stream->time_base;
    // Key frames only, and no frame threading: it would hold a frame back until more packets come.
    grabber->codec->skip_frame = AVDISCARD_NONKEY;
    grabber->codec->thread_type = FF_THREAD_SLICE;
    grabber->codec->thread_count = 0;
    result = avcodec_open2(grabber->codec, codec, NULL);
    if (result < 0) {
        LOGW("Grabber: can't open %s: %s", codec->name, error_string(result));
        grabber_free(grabber);
        return 0;
    }
    return (jlong) (intptr_t) grabber;
}

/**
 * Fills [info] with the picture's displayed width and height (non-square pixels applied, rotation not),
 * its clockwise rotation in degrees and the duration in µs (-1 when unknown).
 */
JNIEXPORT void JNICALL
JNI_NAME(FfmpegFrameGrabber, nativeGetInfo)(JNIEnv *env, jobject thiz, jlong handle, jlongArray info) {
    FrameGrabber *grabber = (FrameGrabber *) (intptr_t) handle;
    AVFormatContext *format = grabber->demuxer->format;
    AVStream *stream = format->streams[grabber->stream];
    int width = stream->codecpar->width;
    int height = stream->codecpar->height;
    AVRational aspect = av_guess_sample_aspect_ratio(format, stream, NULL);
    if (aspect.num > 0 && aspect.den > 0) width = (int) av_rescale(width, aspect.num, aspect.den);
    int64_t duration = -1;
    if (format->duration != AV_NOPTS_VALUE && format->duration > 0) {
        duration = format->duration;
    } else if (stream->duration != AV_NOPTS_VALUE && stream->duration > 0) {
        duration = av_rescale_q(stream->duration, stream->time_base, AV_TIME_BASE_Q);
    }
    jlong values[4] = {width, height, stream_rotation(stream), duration};
    (*env)->SetLongArrayRegion(env, info, 0, 4, values);
}

/** Decodes the first frame from where the demuxer is. Returns 0, AVERROR_EOF or another negative AVERROR. */
static int grabber_decode_next(FrameGrabber *grabber) {
    AVFormatContext *format = grabber->demuxer->format;
    AVPacket *packet = grabber->demuxer->packet;
    int packets = 0;
    int result;
    while ((result = avcodec_receive_frame(grabber->codec, grabber->frame)) == AVERROR(EAGAIN)) {
        if (packets++ >= GRABBER_MAX_PACKETS) return AVERROR(ETIMEDOUT);
        result = av_read_frame(format, packet);
        if (result == AVERROR_EOF) {
            // Whatever the decoder still holds.
            avcodec_send_packet(grabber->codec, NULL);
            continue;
        }
        if (result < 0) return result;
        if (packet->stream_index == grabber->stream) {
            result = avcodec_send_packet(grabber->codec, packet);
            if (result < 0 && result != AVERROR(EAGAIN) && result != AVERROR_INVALIDDATA) {
                av_packet_unref(packet);
                return result;
            }
        }
        av_packet_unref(packet);
    }
    return result;
}

/**
 * Scales the key frame at or before [time_us] into [bitmap], an RGBA_8888 one of any size. Returns the frame's
 * time in µs, or a negative AVERROR when there is no frame to show.
 */
JNIEXPORT jlong JNICALL
JNI_NAME(FfmpegFrameGrabber, nativeGrab)(JNIEnv *env, jobject thiz, jlong handle, jlong time_us, jobject bitmap) {
    FrameGrabber *grabber = (FrameGrabber *) (intptr_t) handle;
    AVFormatContext *format = grabber->demuxer->format;
    AVStream *stream = format->streams[grabber->stream];

    int64_t target = grabber->start_time + av_rescale_q(time_us, AV_TIME_BASE_Q, stream->time_base);
    int result = av_seek_frame(format, grabber->stream, target, AVSEEK_FLAG_BACKWARD);
    // Some demuxers only seek by any frame; the decoder still waits for a key one.
    if (result < 0) result = av_seek_frame(format, grabber->stream, target, AVSEEK_FLAG_BACKWARD | AVSEEK_FLAG_ANY);
    if (result < 0 && time_us > 0) return result;
    avcodec_flush_buffers(grabber->codec);

    result = grabber_decode_next(grabber);
    if (result < 0) return result;
    AVFrame *frame = grabber->frame;

    AndroidBitmapInfo info;
    void *pixels = NULL;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS
        || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        av_frame_unref(frame);
        return AVERROR(EINVAL);
    }
    struct SwsContext *previous = grabber->scaler;
    grabber->scaler = sws_getCachedContext(grabber->scaler, frame->width, frame->height, frame->format,
                                           (int) info.width, (int) info.height, AV_PIX_FMT_RGBA,
                                           SWS_BILINEAR, NULL, NULL, NULL);
    if (!grabber->scaler || AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        av_frame_unref(frame);
        return AVERROR(EINVAL);
    }
    if (grabber->scaler != previous) {
        int full_range = frame->color_range == AVCOL_RANGE_JPEG;
        sws_setColorspaceDetails(grabber->scaler, sws_getCoefficients(video_colorspace(frame)), full_range,
                                 sws_getCoefficients(SWS_CS_DEFAULT), 1, 0, 1 << 16, 1 << 16);
    }
    uint8_t *planes[4] = {pixels, NULL, NULL, NULL};
    int strides[4] = {(int) info.stride, 0, 0, 0};
    sws_scale(grabber->scaler, (const uint8_t *const *) frame->data, frame->linesize, 0, frame->height, planes, strides);
    AndroidBitmap_unlockPixels(env, bitmap);

    int64_t pts = frame->best_effort_timestamp;
    av_frame_unref(frame);
    if (pts == AV_NOPTS_VALUE) return time_us;
    int64_t frame_us = av_rescale_q(pts - grabber->start_time, stream->time_base, AV_TIME_BASE_Q);
    return frame_us < 0 ? 0 : frame_us;
}

JNIEXPORT void JNICALL
JNI_NAME(FfmpegFrameGrabber, nativeClose)(JNIEnv *env, jobject thiz, jlong handle) {
    grabber_free((FrameGrabber *) (intptr_t) handle);
}

// ---- Cover art -------------------------------------------------------------------------------------------

/** The bytes of an image attachment (Matroska keeps cover art as files), or NULL. Sets [is_cover]. */
static const uint8_t *attachment_image(const AVStream *stream, int *size, int *is_cover) {
    if (stream->codecpar->codec_type != AVMEDIA_TYPE_ATTACHMENT || stream->codecpar->extradata_size <= 0) return NULL;
    const AVDictionaryEntry *mime = av_dict_get(stream->metadata, "mimetype", NULL, 0);
    if (!mime || !av_strstart(mime->value, "image/", NULL)) return NULL;
    const AVDictionaryEntry *file_name = av_dict_get(stream->metadata, "filename", NULL, 0);
    *is_cover = file_name && av_stristr(file_name->value, "cover");
    *size = stream->codecpar->extradata_size;
    return stream->codecpar->extradata;
}

/**
 * The picture embedded in the media behind [fd], which it closes, as the file keeps it: JPEG or PNG
 * usually. The front cover where the file tells the pictures apart. NULL when there is none.
 */
JNIEXPORT jbyteArray JNICALL
JNI_NAME(FfmpegCoverArt, nativeRead)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return NULL;
    const uint8_t *best = NULL;
    int best_size = 0;
    for (unsigned i = 0; i < demuxer->format->nb_streams; i++) {
        const AVStream *stream = demuxer->format->streams[i];
        const uint8_t *data = NULL;
        int size = 0, is_front = 0;
        if ((stream->disposition & AV_DISPOSITION_ATTACHED_PIC) && stream->attached_pic.size > 0) {
            data = stream->attached_pic.data;
            size = stream->attached_pic.size;
            // ID3 and FLAC picture types come through as "Cover (front)" and the like.
            const AVDictionaryEntry *comment = av_dict_get(stream->metadata, "comment", NULL, 0);
            is_front = comment && av_stristr(comment->value, "front");
        } else {
            data = attachment_image(stream, &size, &is_front);
        }
        if (!data) continue;
        if (!best || is_front) {
            best = data;
            best_size = size;
        }
        if (is_front) break;
    }
    jbyteArray result = NULL;
    if (best) {
        result = (*env)->NewByteArray(env, best_size);
        if (result) (*env)->SetByteArrayRegion(env, result, 0, best_size, (const jbyte *) best);
    }
    demuxer_free(demuxer);
    return result;
}

/** [key] from the container's tags, else from the first audio stream's (Ogg keeps its tags there). */
static const char *tag_value(const AVFormatContext *format, const char *key) {
    const AVDictionaryEntry *entry = av_dict_get(format->metadata, key, NULL, 0);
    if (entry && entry->value[0]) return entry->value;
    for (unsigned i = 0; i < format->nb_streams; i++) {
        if (format->streams[i]->codecpar->codec_type != AVMEDIA_TYPE_AUDIO) continue;
        entry = av_dict_get(format->streams[i]->metadata, key, NULL, 0);
        if (entry && entry->value[0]) return entry->value;
    }
    return NULL;
}

/** Title, artist and album of the media behind [fd], which it closes; an element is NULL when the tag isn't there. */
JNIEXPORT jobjectArray JNICALL
JNI_NAME(FfmpegCoverArt, nativeReadTags)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return NULL;
    static const char *const keys[] = {"title", "artist", "album"};
    jclass string_class = (*env)->FindClass(env, "java/lang/String");
    jobjectArray result = string_class ? (*env)->NewObjectArray(env, 3, string_class, NULL) : NULL;
    for (int i = 0; result && i < 3; i++) {
        const char *value = tag_value(demuxer->format, keys[i]);
        if (!value) continue;
        jstring string = (*env)->NewStringUTF(env, value);
        if (!string) break;
        (*env)->SetObjectArrayElement(env, result, i, string);
        (*env)->DeleteLocalRef(env, string);
    }
    demuxer_free(demuxer);
    return result;
}

/** Whether [key] names a song text: `lyrics`, ID3's `lyrics-<desc>-<lang>`, Vorbis' `UNSYNCEDLYRICS` and `SYNCEDLYRICS`. */
static int is_lyrics_key(const char *key) {
    return av_strncasecmp(key, "lyrics", 6) == 0 || av_strcasecmp(key, "unsyncedlyrics") == 0 ||
           av_strcasecmp(key, "syncedlyrics") == 0;
}

/** Collects the song texts in [metadata] into [result] from [count] on; returns the new count. */
static int collect_lyrics(JNIEnv *env, const AVDictionary *metadata, jobjectArray result, int count, int capacity) {
    const AVDictionaryEntry *entry = NULL;
    while (count < capacity && (entry = av_dict_iterate(metadata, entry))) {
        if (!is_lyrics_key(entry->key) || !entry->value[0]) continue;
        jstring text = (*env)->NewStringUTF(env, entry->value);
        if (!text) break;
        (*env)->SetObjectArrayElement(env, result, count++, text);
        (*env)->DeleteLocalRef(env, text);
    }
    return count;
}

/** The song texts in the tags of the media behind [fd], which it closes; NULL when it can't be opened. */
JNIEXPORT jobjectArray JNICALL
JNI_NAME(FfmpegCoverArt, nativeReadLyrics)(JNIEnv *env, jclass clazz, jint fd, jstring name) {
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return NULL;
    enum { CAPACITY = 8 };
    jclass string_class = (*env)->FindClass(env, "java/lang/String");
    jobjectArray result = string_class ? (*env)->NewObjectArray(env, CAPACITY, string_class, NULL) : NULL;
    if (result) {
        int count = collect_lyrics(env, demuxer->format->metadata, result, 0, CAPACITY);
        for (unsigned i = 0; i < demuxer->format->nb_streams; i++) {
            if (demuxer->format->streams[i]->codecpar->codec_type != AVMEDIA_TYPE_AUDIO) continue;
            count = collect_lyrics(env, demuxer->format->streams[i]->metadata, result, count, CAPACITY);
        }
    }
    demuxer_free(demuxer);
    return result;
}

// ---- PCM for scratching -------------------------------------------------------------------------------

/**
 * Decodes the audio behind [fd], which it closes, from [start_us] on into [output]: mono, 16-bit, at
 * [sample_rate], as many samples as it holds or as there are. Returns the number written, or a negative
 * AVERROR when there is no audio it can decode.
 */
JNIEXPORT jint JNICALL
JNI_NAME(FfmpegPcmReader, nativeRead)(JNIEnv *env, jclass clazz, jint fd, jstring name, jlong start_us,
                                      jshortArray output, jint sample_rate, jint channels) {
    if (channels != 1 && channels != 2) return AVERROR(EINVAL);
    Demuxer *demuxer = demuxer_open_header(env, fd, name);
    if (!demuxer) return AVERROR_INVALIDDATA;
    AVFormatContext *format = demuxer->format;
    int result = avformat_find_stream_info(format, NULL);
    int index = result >= 0 ? av_find_best_stream(format, AVMEDIA_TYPE_AUDIO, -1, -1, NULL, 0) : result;
    if (index < 0) {
        demuxer_free(demuxer);
        return index;
    }
    AVStream *stream = format->streams[index];
    for (unsigned i = 0; i < format->nb_streams; i++) {
        if ((int) i != index) format->streams[i]->discard = AVDISCARD_ALL;
    }
    const AVCodec *codec = avcodec_find_decoder(stream->codecpar->codec_id);
    AVCodecContext *context = codec ? avcodec_alloc_context3(codec) : NULL;
    result = context ? avcodec_parameters_to_context(context, stream->codecpar) : AVERROR_DECODER_NOT_FOUND;
    if (result >= 0) result = avcodec_open2(context, codec, NULL);
    AVFrame *frame = av_frame_alloc();
    if (result < 0 || !frame) {
        av_frame_free(&frame);
        avcodec_free_context(&context);
        demuxer_free(demuxer);
        return result < 0 ? result : AVERROR(ENOMEM);
    }

    int64_t start_time = format->start_time != AV_NOPTS_VALUE ? format->start_time : 0;
    if (start_us > 0) {
        int64_t target = av_rescale_q(start_us + start_time, AV_TIME_BASE_Q, stream->time_base);
        if (av_seek_frame(format, index, target, AVSEEK_FLAG_BACKWARD) < 0) start_us = 0;
    }

    // In frames: a sample of each channel, interleaved.
    jsize capacity = (*env)->GetArrayLength(env, output) / channels;
    jshort *out = (*env)->GetShortArrayElements(env, output, NULL);
    SwrContext *resampler = NULL;
    int16_t *converted = NULL;
    int converted_capacity = 0;
    int written = 0;
    // Samples to drop before [start_us]: the seek lands on a packet at or before it.
    int64_t skip = -1;
    AVPacket *packet = demuxer->packet;
    int draining = 0;
    // Set when the audio can't be converted: nothing more to do. Until the first frame there is simply
    // none yet (a cover picture may come first, or a decoder may want a few packets).
    int failed = 0;
    while (written < capacity) {
        if (!draining) {
            result = av_read_frame(format, packet);
            if (result < 0) {
                draining = 1;
                avcodec_send_packet(context, NULL);
            } else {
                if (packet->stream_index == index) avcodec_send_packet(context, packet);
                av_packet_unref(packet);
            }
        }
        while (written < capacity && avcodec_receive_frame(context, frame) >= 0) {
            if (!resampler) {
                AVChannelLayout in_layout = {0};
                AVChannelLayout out_layout = channels == 2 ? (AVChannelLayout) AV_CHANNEL_LAYOUT_STEREO
                                                           : (AVChannelLayout) AV_CHANNEL_LAYOUT_MONO;
                if (frame->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC) {
                    av_channel_layout_default(&in_layout, frame->ch_layout.nb_channels);
                } else {
                    av_channel_layout_copy(&in_layout, &frame->ch_layout);
                }
                if (swr_alloc_set_opts2(&resampler, &out_layout, AV_SAMPLE_FMT_S16, sample_rate, &in_layout, frame->format,
                                        frame->sample_rate, 0, NULL) < 0 || swr_init(resampler) < 0) {
                    swr_free(&resampler);
                }
                av_channel_layout_uninit(&in_layout);
                if (!resampler) {
                    failed = 1;
                    break;
                }
            }
            if (skip < 0) {
                int64_t pts = frame->best_effort_timestamp;
                int64_t frame_us = pts == AV_NOPTS_VALUE ? start_us
                                                         : av_rescale_q(pts, stream->time_base, AV_TIME_BASE_Q) - start_time;
                skip = start_us > frame_us ? (start_us - frame_us) * sample_rate / AV_TIME_BASE : 0;
            }
            int needed = swr_get_out_samples(resampler, frame->nb_samples);
            if (needed > converted_capacity) {
                av_freep(&converted);
                converted = av_malloc_array(needed, channels * sizeof(int16_t));
                converted_capacity = converted ? needed : 0;
                if (!converted) break;
            }
            uint8_t *planes[1] = {(uint8_t *) converted};
            int count = swr_convert(resampler, planes, needed, (const uint8_t **) frame->extended_data, frame->nb_samples);
            av_frame_unref(frame);
            int from = 0;
            if (skip > 0) {
                from = (int) FFMIN(skip, count);
                skip -= from;
            }
            int take = FFMIN(count - from, capacity - written);
            if (take > 0) {
                memcpy(out + written * channels, converted + from * channels, take * channels * sizeof(int16_t));
                written += take;
            }
        }
        if (draining || failed) break;
    }
    (*env)->ReleaseShortArrayElements(env, output, out, 0);
    av_freep(&converted);
    swr_free(&resampler);
    av_frame_free(&frame);
    avcodec_free_context(&context);
    demuxer_free(demuxer);
    return written;
}
