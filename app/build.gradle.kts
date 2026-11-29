// The app shell: Application, MainActivity and the Koin graph root. Feature and core code lives in its own modules.
plugins {
    id("cologne.android.application")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne"

    defaultConfig {
        applicationId = "com.onthecrow.projectcologne"
        versionCode = 1
        versionName = "0.1"

        ndk {
            // The ABIs ffmpeg/build.sh builds FFmpeg for.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    lint {
        // ffmpeg/build.sh builds x86_64 only on request (it needs nasm); phones are ARM.
        disable += "ChromeOsAbiSupport"
    }
    packaging {
        jniLibs {
            // FFmpeg is stripped by ffmpeg/build.sh already.
            keepDebugSymbols += "**/libav*.so"
            keepDebugSymbols += "**/libsw*.so"
        }
    }
}

dependencies {
    implementation(projects.core.coroutines)
    implementation(projects.core.designsystem)
    implementation(projects.core.navigation.impl)
    implementation(projects.core.playback.impl)
    implementation(projects.feature.library.logicImpl)
    implementation(projects.feature.library.uiApi)
    implementation(projects.feature.library.uiImpl)
    implementation(projects.feature.videoplayer.uiApi)
    implementation(projects.feature.videoplayer.uiImpl)
    implementation(projects.feature.audioplayer.uiApi)
    implementation(projects.feature.audioplayer.uiImpl)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.android)
}
