#!/usr/bin/env bash
#
# Builds the FFmpeg shared libraries (LGPL, no GPL/nonfree parts) with dav1d linked in, for :core:ffmpeg.
#
#   ffmpeg/build.sh                         # arm64-v8a and armeabi-v7a
#   ABIS="arm64-v8a" ffmpeg/build.sh        # one ABI
#   ABIS="arm64-v8a x86_64" ffmpeg/build.sh # x86_64 needs nasm
#
# Output: ffmpeg/out/<abi>/{include,lib}. :core:ffmpeg picks it up through CMake and packages the .so files.
# Sources and build trees live in ffmpeg/.work (ignored by git).
#
# Needs: the Android NDK, a host C compiler, make, pkg-config, meson and ninja (dav1d), nasm (x86_64 only).
#   brew install meson ninja pkg-config nasm
#
# The codec list is in the "Components" section below; `configure` only warns about a name it doesn't
# know, so the script checks the result against EXPECTED_* at the end of each ABI's configure step.

set -euo pipefail

FFMPEG_VERSION="${FFMPEG_VERSION:-9.1}"
DAV1D_VERSION="${DAV1D_VERSION:-1.5.5}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a}"
# minSdk of the app.
ANDROID_API="${ANDROID_API:-26}"
JOBS="${JOBS:-$(getconf _NPROCESSORS_ONLN)}"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK="$ROOT/.work"
SOURCES="$WORK/sources"
OUT="$ROOT/out"

log() { printf '\n==> %s\n' "$*"; }
die() { printf 'error: %s\n' "$*" >&2; exit 1; }

# --- NDK --------------------------------------------------------------------------------------------

find_ndk() {
    if [[ -n "${ANDROID_NDK_HOME:-}" ]]; then echo "$ANDROID_NDK_HOME"; return; fi
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -z "$sdk" && -f "$ROOT/../local.properties" ]]; then
        sdk="$(sed -n 's/^sdk\.dir=//p' "$ROOT/../local.properties")"
    fi
    [[ -d "$sdk/ndk" ]] || die "No NDK found: set ANDROID_NDK_HOME or install one with the SDK manager"
    # The newest installed one.
    ls -d "$sdk"/ndk/* | sort -V | tail -1
}

NDK="$(find_ndk)"
case "$(uname -s)" in
    Darwin) HOST_TAG="darwin-x86_64" ;;
    Linux) HOST_TAG="linux-x86_64" ;;
    *) die "Unsupported host: $(uname -s)" ;;
esac
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG"
[[ -x "$TOOLCHAIN/bin/clang" ]] || die "No toolchain in $TOOLCHAIN"

for tool in make pkg-config meson ninja curl tar; do
    command -v "$tool" >/dev/null || die "'$tool' is not installed (brew install meson ninja pkg-config)"
done

# FFmpeg builds a few generators for the host. A macOS toolchain older than its default SDK can't link
# them ("tapi error: malformed file"); pick an SDK the host compiler does link against.
host_cc_works() {
    mkdir -p "$WORK"
    echo 'int main(void) { return 0; }' | "${HOST_CC:-cc}" -x c - -o "$WORK/host-check" 2>/dev/null
}
if ! host_cc_works; then
    found=""
    if [[ "$(uname -s)" == "Darwin" ]]; then
        for sdk in $(ls -d /Library/Developer/CommandLineTools/SDKs/MacOSX*.sdk 2>/dev/null | sort -Vr); do
            if SDKROOT="$sdk" host_cc_works; then found="$sdk"; break; fi
        done
    fi
    [[ -n "$found" ]] || die "The host compiler '${HOST_CC:-cc}' can't link a program; set HOST_CC or SDKROOT"
    export SDKROOT="$found"
    log "Host compiler: using SDKROOT=$SDKROOT"
fi

# --- Sources ----------------------------------------------------------------------------------------

fetch() {
    local url="$1" archive="$2" dir="$3"
    if [[ ! -d "$SOURCES/$dir" ]]; then
        log "Downloading $url"
        mkdir -p "$SOURCES"
        curl --fail --location --retry 3 -o "$SOURCES/$archive" "$url"
        tar -xf "$SOURCES/$archive" -C "$SOURCES"
        rm "$SOURCES/$archive"
    fi
}

fetch "https://ffmpeg.org/releases/ffmpeg-$FFMPEG_VERSION.tar.xz" "ffmpeg.tar.xz" "ffmpeg-$FFMPEG_VERSION"
fetch "https://code.videolan.org/videolan/dav1d/-/archive/$DAV1D_VERSION/dav1d-$DAV1D_VERSION.tar.bz2" \
    "dav1d.tar.bz2" "dav1d-$DAV1D_VERSION"

# --- Components -------------------------------------------------------------------------------------
# MediaCodec goes first in the player, so this is the software fallback: what hardware can't do
# (Hi10P, 4:2:2/4:4:4, VC-1, MPEG-4 ASP, legacy codecs) and the containers Media3 doesn't parse.

DECODERS=(
    # Video: modern. AV1 only through libdav1d: FFmpeg's own av1 decoder needs hardware.
    h264 hevc vp8 vp9 libdav1d vvc
    # Video: the MPEG family and the DivX/Xvid era
    mpeg1video mpeg2video mpeg4 h263 h263i h263p flv
    msmpeg4v1 msmpeg4v2 msmpeg4v3
    # Video: Microsoft / Real / On2 / Xiph / Apple
    wmv1 wmv2 wmv3 vc1 mss2
    rv10 rv20 rv30 rv40 rv60
    vp3 vp4 vp5 vp6 vp6a vp6f vp7 theora
    svq1 svq3 cinepak qtrle rpza smc
    indeo2 indeo3 indeo4 indeo5 msvideo1 msrle
    # Video: cameras, editing, lossless, screen capture
    mjpeg mjpegb dvvideo prores dnxhd cfhd jpeg2000
    ffv1 huffyuv ffvhuff utvideo magicyuv lagarith
    rawvideo v210 png
    tscc tscc2 cscd zmbv flashsv flashsv2 fraps g2m
    cavs dirac
    # Audio: the main ones
    aac aac_latm mp1 mp2 mp3 ac3 eac3
    dca truehd mlp vorbis opus
    # Audio: lossless and hi-res
    flac alac ape wavpack tta tak als
    'dsd_*' dst
    'pcm_*'
    # Audio: Microsoft / Real / Sony / other legacy
    wmav1 wmav2 wmapro wmalossless wmavoice
    cook ra_144 ra_288 sipr ralf
    atrac1 atrac3 atrac3p mpc7 mpc8
    amrnb amrwb gsm gsm_ms speex qcelp evrc
    nellymoser qdm2 qdmc truespeech g722 g723_1 g729
    'adpcm_*'
    # Subtitles
    ass ssa subrip srt webvtt movtext text
    microdvd subviewer sami mpl2 realtext
    pgssub dvdsub dvbsub xsub ccaption
)

DEMUXERS=(
    mov matroska avi mpegts mpegps flv asf rm
    ogg nut mxf dv wtv nsv swf ivf gxf
    wav w64 aiff caf au flac mp3 aac ac3 eac3
    dts dtshd truehd mlp ape wv tta tak mpc mpc8
    dsf iff amr
    h264 hevc vvc av1 obu m4v mpegvideo vc1 mjpeg
    srt ass webvtt microdvd sami subviewer mpl2 sup
)

PARSERS=(
    h264 hevc vvc av1 vp8 vp9 vp3 mpeg4video mpegvideo
    vc1 h263 mjpeg rv34 cavsvideo dirac dnxhd
    aac aac_latm ac3 mpegaudio dca mlp flac opus vorbis
    cook sipr tak gsm amr dvbsub dvdsub
)

BSFS=(
    h264_mp4toannexb hevc_mp4toannexb vvc_mp4toannexb
    aac_adtstoasc mpeg4_unpack_bframes extract_extradata
    vp9_superframe vp9_superframe_split av1_frame_split
    truehd_core eac3_core dca_core
)

# A few names per group that must end up enabled; a typo in the lists above would otherwise pass silently.
EXPECTED_DECODERS="h264 hevc vp9 libdav1d mpeg4 msmpeg4v3 wmv3 vc1 rv40 aac mp3 ac3 eac3 dca truehd flac alac ape wavpack wmav2 wmapro cook dsd_lsbf pcm_s16le adpcm_ms"
EXPECTED_DEMUXERS="mov matroska avi mpegts mpegps flv asf rm ogg wav flac mp3 ape wv dsf"

join() { local IFS=,; echo "$*"; }

# --- Per-ABI build ----------------------------------------------------------------------------------

build_abi() {
    local abi="$1" triple arch cpu meson_cpu_family meson_cpu extra_cflags="" asm_flags=()
    case "$abi" in
        arm64-v8a)
            triple="aarch64-linux-android"; arch="aarch64"; cpu="armv8-a"
            meson_cpu_family="aarch64"; meson_cpu="armv8-a" ;;
        armeabi-v7a)
            triple="armv7a-linux-androideabi"; arch="arm"; cpu="armv7-a"
            meson_cpu_family="arm"; meson_cpu="armv7-a"
            extra_cflags="-mfpu=neon -mfloat-abi=softfp" ;;
        x86_64)
            triple="x86_64-linux-android"; arch="x86_64"; cpu="x86-64"
            meson_cpu_family="x86_64"; meson_cpu="x86_64"
            command -v nasm >/dev/null || die "x86_64 needs nasm (brew install nasm)" ;;
        *) die "Unsupported ABI: $abi" ;;
    esac

    local cc="$TOOLCHAIN/bin/${triple}${ANDROID_API}-clang"
    local cxx="$TOOLCHAIN/bin/${triple}${ANDROID_API}-clang++"
    local build="$WORK/build/$abi"
    local deps="$build/deps"
    local prefix="$OUT/$abi"
    # Google Play asks for 16 KB pages on target API 35+.
    local page_flags="-Wl,-z,max-page-size=16384"

    rm -rf "$build" "$prefix"
    mkdir -p "$build" "$deps"

    # dav1d: a static library that ends up inside libavcodec.so.
    log "[$abi] dav1d $DAV1D_VERSION"
    cat > "$build/meson-cross.ini" <<EOF
[binaries]
c = '$cc'
cpp = '$cxx'
ar = '$TOOLCHAIN/bin/llvm-ar'
strip = '$TOOLCHAIN/bin/llvm-strip'
pkg-config = 'pkg-config'

[host_machine]
system = 'android'
cpu_family = '$meson_cpu_family'
cpu = '$meson_cpu'
endian = 'little'
EOF
    meson setup "$build/dav1d" "$SOURCES/dav1d-$DAV1D_VERSION" \
        --cross-file "$build/meson-cross.ini" \
        --prefix "$deps" --libdir lib \
        --buildtype release --default-library static \
        -Denable_tools=false -Denable_tests=false -Db_lto=false \
        ${extra_cflags:+-Dc_args="$extra_cflags"} >"$build/dav1d-setup.log" 2>&1 \
        || { tail -40 "$build/dav1d-setup.log"; die "[$abi] dav1d: meson setup failed"; }
    ninja -C "$build/dav1d" -j "$JOBS" install >"$build/dav1d-build.log" 2>&1 \
        || { tail -40 "$build/dav1d-build.log"; die "[$abi] dav1d: build failed"; }

    log "[$abi] FFmpeg $FFMPEG_VERSION: configure"
    mkdir -p "$build/ffmpeg"
    pushd "$build/ffmpeg" >/dev/null
    PKG_CONFIG_LIBDIR="$deps/lib/pkgconfig" "$SOURCES/ffmpeg-$FFMPEG_VERSION/configure" \
        --prefix="$prefix" \
        --target-os=android --arch="$arch" --cpu="$cpu" \
        --enable-cross-compile \
        --cc="$cc" --cxx="$cxx" --host-cc="${HOST_CC:-cc}" \
        --ar="$TOOLCHAIN/bin/llvm-ar" --nm="$TOOLCHAIN/bin/llvm-nm" \
        --ranlib="$TOOLCHAIN/bin/llvm-ranlib" --strip="$TOOLCHAIN/bin/llvm-strip" \
        --sysroot="$TOOLCHAIN/sysroot" \
        --pkg-config=pkg-config --pkg-config-flags=--static \
        --extra-cflags="-O2 -ffunction-sections -fdata-sections $extra_cflags" \
        --extra-ldflags="-Wl,--gc-sections $page_flags" \
        --enable-shared --disable-static --enable-pic \
        --disable-everything --disable-programs --disable-doc \
        --disable-avdevice --disable-avfilter \
        `# I/O goes through the app (a file descriptor today, Media3 DataSource later): no TLS libraries.` \
        --disable-network \
        --enable-swresample --enable-swscale \
        --enable-zlib --enable-libdav1d \
        --enable-decoder="$(join "${DECODERS[@]}")" \
        --enable-demuxer="$(join "${DEMUXERS[@]}")" \
        --enable-parser="$(join "${PARSERS[@]}")" \
        --enable-bsf="$(join "${BSFS[@]}")" \
        --enable-protocol=file \
        >"$build/ffmpeg-configure.log" 2>&1 \
        || { tail -40 "$build/ffmpeg-configure.log" ffbuild/config.log 2>/dev/null; die "[$abi] FFmpeg: configure failed"; }

    grep -i "did not match" "$build/ffmpeg-configure.log" || true
    local missing=""
    for name in $EXPECTED_DECODERS; do
        grep -q "^#define CONFIG_$(echo "$name" | tr '[:lower:]' '[:upper:]')_DECODER 1" config_components.h || missing+=" decoder:$name"
    done
    for name in $EXPECTED_DEMUXERS; do
        grep -q "^#define CONFIG_$(echo "$name" | tr '[:lower:]' '[:upper:]')_DEMUXER 1" config_components.h || missing+=" demuxer:$name"
    done
    [[ -z "$missing" ]] || die "[$abi] FFmpeg: not enabled:$missing"
    # Anything GPL or nonfree would make the build unusable in a closed app.
    grep -q "^#define CONFIG_GPL 0" config.h || die "[$abi] FFmpeg: the build is GPL"
    grep -q "^#define CONFIG_NONFREE 0" config.h || die "[$abi] FFmpeg: the build is nonfree"

    log "[$abi] FFmpeg $FFMPEG_VERSION: build"
    make -j "$JOBS" >"$build/ffmpeg-build.log" 2>&1 \
        || { tail -60 "$build/ffmpeg-build.log"; die "[$abi] FFmpeg: build failed"; }
    make install >>"$build/ffmpeg-build.log" 2>&1
    popd >/dev/null

    rm -rf "$prefix/share" "$prefix/lib/pkgconfig"
    "$TOOLCHAIN/bin/llvm-strip" --strip-unneeded "$prefix"/lib/*.so
    log "[$abi] done:"
    ls -lh "$prefix"/lib/*.so | awk '{ print "    " $5 "  " $9 }'
}

for abi in $ABIS; do
    build_abi "$abi"
done

log "FFmpeg $FFMPEG_VERSION + dav1d $DAV1D_VERSION are in $OUT"
