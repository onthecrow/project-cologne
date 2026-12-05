// FFmpeg as the software fallback of the player: Media3 renderers over its decoders and an extractor
// over its demuxers. The FFmpeg libraries themselves come from ffmpeg/build.sh.
plugins {
    id("cologne.android.library")
}

/** ABIs ffmpeg/build.sh has been run for. With none the module has no native code and reports itself unavailable. */
val ffmpegRoot = rootProject.layout.projectDirectory.dir("ffmpeg/out").asFile
val ffmpegAbis = ffmpegRoot.listFiles { file -> file.resolve("lib/libavcodec.so").isFile }
    ?.map { it.name }
    .orEmpty()

android {
    namespace = "com.onthecrow.projectcologne.core.ffmpeg"
    ndkVersion = libs.versions.android.ndk.get()

    defaultConfig {
        // The JNI names R8 must leave alone, for any app minifying this module.
        consumerProguardFiles("consumer-rules.pro")
    }

    if (ffmpegAbis.isNotEmpty()) {
        defaultConfig {
            ndk {
                abiFilters += ffmpegAbis
            }
            externalNativeBuild {
                cmake {
                    arguments += "-DFFMPEG_ROOT=${ffmpegRoot.absolutePath}"
                }
            }
        }
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    } else {
        logger.warn("FFmpeg isn't built: run ffmpeg/build.sh, or only what the device decodes will play")
    }

    lint {
        // The whole module is built on Media3's unstable API.
        disable += "UnsafeOptInUsageError"
        // ffmpeg/build.sh builds x86_64 only on request (it needs nasm); phones are ARM.
        disable += "ChromeOsAbiSupport"
    }
}

dependencies {
    api(libs.media3.exoplayer)
    implementation(libs.media3.common)
    implementation(libs.media3.decoder)
}
