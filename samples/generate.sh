#!/usr/bin/env bash
#
# Generates the test media of the debug build: one short file per codec and container worth checking,
# into app/src/debug/assets/samples/{video,audio}. Release builds don't include them.
#
#   samples/generate.sh
#
# Needs ffmpeg with libx264, libx265, libsvtav1, libvpx, libopus and libmp3lame (Homebrew's has them),
# and python3 for the DSD file.
#
# Video is FFmpeg's test pattern with a running clock; the audio beeps once a second, on the second, so
# A/V sync and seeking can be checked by eye and ear. APE, TAK and Musepack aren't here: FFmpeg has no
# encoder for them. Drop such files into the folders by hand.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT/app/src/debug/assets/samples"
VIDEO_SECONDS=6
AUDIO_SECONDS=5

command -v ffmpeg >/dev/null || { echo "error: ffmpeg is not installed (brew install ffmpeg)" >&2; exit 1; }
command -v python3 >/dev/null || { echo "error: python3 is not installed" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/video" "$OUT/audio"

failed=()

# video <file name> [ffmpeg output options...]; SIZE overrides 640x360.
video() {
    local name="$1"; shift
    local size="${SIZE:-640x360}"
    if ffmpeg -hide_banner -loglevel error -y \
        -f lavfi -i "testsrc2=size=$size:rate=25:duration=$VIDEO_SECONDS" \
        -f lavfi -i "sine=frequency=440:beep_factor=4:sample_rate=48000:duration=$VIDEO_SECONDS" \
        -map 0:v -map 1:a "$@" "$OUT/video/$name"; then
        echo "  video/$name"
    else
        failed+=("video/$name")
    fi
}

# audio <file name> [ffmpeg output options...]
audio() {
    local name="$1"; shift
    if ffmpeg -hide_banner -loglevel error -y \
        -f lavfi -i "sine=frequency=440:beep_factor=4:sample_rate=48000:duration=$AUDIO_SECONDS" \
        "$@" "$OUT/audio/$name"; then
        echo "  audio/$name"
    else
        failed+=("audio/$name")
    fi
}

X264=(-c:v libx264 -preset veryfast -b:v 600k)
X265=(-c:v libx265 -preset veryfast -b:v 400k -x265-params log-level=error)

echo "Video:"
# Through MediaCodec on most devices.
video "H.264 + AAC.mp4" "${X264[@]}" -pix_fmt yuv420p -c:a aac -b:a 128k -ac 2
video "HEVC + AAC.mp4" "${X265[@]}" -pix_fmt yuv420p -tag:v hvc1 -c:a aac -b:a 128k -ac 2
video "VP9 + Opus.webm" -c:v libvpx-vp9 -b:v 400k -deadline realtime -cpu-used 8 -c:a libopus -b:a 96k -ac 2
SVT_LOG=1 video "AV1 + Opus.webm" -c:v libsvtav1 -preset 10 -crf 40 -pix_fmt yuv420p -c:a libopus -b:a 96k -ac 2
video "MPEG-4 + AAC.mp4" -c:v mpeg4 -b:v 800k -c:a aac -b:a 128k -ac 2
# Profiles phones rarely decode in hardware: the fallback after a MediaCodec error, or FFmpeg from the start.
video "H.264 High 10 + AC-3.mkv" "${X264[@]}" -pix_fmt yuv420p10le -c:a ac3 -b:a 192k -ac 2
video "H.264 4-4-4 + FLAC.mkv" "${X264[@]}" -pix_fmt yuv444p -c:a flac -ac 2
video "HEVC Main10 + DTS.mkv" "${X265[@]}" -pix_fmt yuv420p10le -c:a dca -strict -2 -b:a 768k -ac 2
video "VP8 + Vorbis.webm" -c:v libvpx -b:v 500k -deadline realtime -cpu-used 8 -c:a vorbis -strict -2 -ac 2
# Containers Media3 doesn't read, or reads worse than FFmpeg.
video "MPEG-4 ASP Xvid B-frames + MP3.avi" -c:v mpeg4 -vtag XVID -bf 2 -q:v 9 -c:a libmp3lame -b:a 128k -ac 2
video "DivX 3 MS-MPEG4v3 + MP3.avi" -c:v msmpeg4 -q:v 9 -c:a libmp3lame -b:a 128k -ac 2
SIZE=320x180 video "MJPEG + PCM.avi" -c:v mjpeg -q:v 8 -c:a pcm_s16le -ar 22050 -ac 1
video "WMV2 + WMA2.wmv" -c:v wmv2 -b:v 800k -c:a wmav2 -b:a 128k -ac 2
video "MPEG-4 + WMA2.asf" -c:v mpeg4 -bf 2 -b:v 800k -c:a wmav2 -b:a 128k -ac 2 -f asf
video "RealVideo 2 + AC-3.rm" -c:v rv20 -b:v 800k -c:a ac3 -b:a 192k -ac 2
video "Sorenson Spark + MP3.flv" -c:v flv -b:v 800k -c:a libmp3lame -b:a 128k -ar 44100 -ac 2
video "H.264 + AAC.flv" "${X264[@]}" -pix_fmt yuv420p -c:a aac -b:a 128k -ar 44100 -ac 2
video "MPEG-2 + MP2.mpg" -c:v mpeg2video -b:v 800k -c:a mp2 -b:a 192k -ac 2
video "MPEG-2 + AC-3.ts" -c:v mpeg2video -b:v 800k -c:a ac3 -b:a 192k -ac 2
SIZE=720x480 video "MPEG-2 anamorphic 16-9 + AC-3.mkv" -c:v mpeg2video -b:v 800k -aspect 16:9 -c:a ac3 -b:a 192k -ac 2
SIZE=320x180 video "ProRes 422 Proxy + PCM.mov" -c:v prores_ks -profile:v 0 -c:a pcm_s16le -ar 22050 -ac 1
SIZE=320x180 video "FFV1 + FLAC.mkv" -c:v ffv1 -c:a flac -ac 2
# Player features rather than codecs.
video "H.264 + E-AC-3 + AAC two audio tracks.mkv" "${X264[@]}" -pix_fmt yuv420p -map 1:a \
    -c:a:0 eac3 -b:a:0 192k -c:a:1 aac -b:a:1 128k -ac 2 \
    -metadata:s:a:0 language=eng -metadata:s:a:1 language=rus
# The rotation is container metadata; FFmpeg writes it only when remuxing a file, not while encoding.
rotated="video/H.264 rotated 90 degrees + AAC.mp4"
if ffmpeg -hide_banner -loglevel error -y -display_rotation:v:0 90 -i "$OUT/video/H.264 + AAC.mp4" \
    -c copy "$OUT/$rotated"; then
    echo "  $rotated"
else
    failed+=("$rotated")
fi

echo "Audio:"
audio "MP3 320 kbps.mp3" -c:a libmp3lame -b:a 320k -ac 2
audio "AAC-LC.m4a" -c:a aac -b:a 192k -ac 2
audio "ALAC 24-bit 96 kHz.m4a" -c:a alac -sample_fmt s32p -ar 96000 -ac 1
audio "FLAC 24-bit 192 kHz.flac" -c:a flac -sample_fmt s32 -bits_per_raw_sample 24 -ar 192000 -ac 2
audio "WAV 24-bit 48 kHz.wav" -c:a pcm_s24le -ac 2
audio "WAV 32-bit float.wav" -c:a pcm_f32le -ac 1
audio "WAV ADPCM MS.wav" -c:a adpcm_ms -ac 2
audio "AIFF 16-bit.aiff" -c:a pcm_s16be -ac 2
audio "Opus.opus" -c:a libopus -b:a 128k -ac 2
audio "Vorbis.ogg" -c:a vorbis -strict -2 -ac 2
audio "WMA2.wma" -c:a wmav2 -b:a 128k -ac 2
audio "WavPack.wv" -c:a wavpack -ac 2
audio "TTA.tta" -c:a tta -ac 2
audio "TrueHD 5.1.mka" -c:a truehd -strict -2 -ac 6
audio "DTS 5.1.dts" -c:a dca -strict -2 -b:a 768k -ac 6
audio "AC-3 5.1.ac3" -c:a ac3 -b:a 384k -ac 6
audio "E-AC-3.eac3" -c:a eac3 -b:a 192k -ac 2
audio "MP2.mp2" -c:a mp2 -b:a 192k -ac 2
audio "RealAudio 14.4.ra" -c:a real_144 -ar 8000 -ac 1 -f rm
if python3 "$ROOT/samples/make_dsf.py" "$OUT/audio/DSD64.dsf" 2; then
    echo "  audio/DSD64.dsf"
else
    failed+=("audio/DSD64.dsf")
fi

echo
du -sh "$OUT/video" "$OUT/audio"
if [[ ${#failed[@]} -gt 0 ]]; then
    printf 'error: not generated: %s\n' "${failed[@]}" >&2
    exit 1
fi
