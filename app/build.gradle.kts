// The app shell: Application, MainActivity and the Koin graph root. Feature and core code lives in its own modules.
import java.util.Properties

plugins {
    id("cologne.android.application")
    id("cologne.android.compose")
    alias(libs.plugins.baselineprofile)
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

    // Release signing from signing/credentials.properties (storeFile, storePassword, keyAlias, keyPassword),
    // kept out of git with the keystore. Without it the release is built unsigned.
    val signingProperties = rootProject.file("signing/credentials.properties").takeIf { it.isFile }?.let { file ->
        Properties().apply { file.inputStream().use(::load) }
    }
    signingConfigs {
        if (signingProperties != null) {
            create("release") {
                storeFile = rootProject.file("signing/${signingProperties.getProperty("storeFile")}")
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            // R8 in full mode: code shrunk, optimised and obfuscated; unused resources removed after it.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            ndk {
                // Native crash reports symbolicated in Play Console; the symbols go with the bundle, not the app.
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }
    lint {
        // ffmpeg/build.sh builds x86_64 only on request (it needs nasm); phones are ARM.
        disable += "ChromeOsAbiSupport"
    }
    packaging {
        resources {
            // Build-time leftovers no app needs at run time.
            excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "DebugProbesKt.bin")
        }
        jniLibs {
            // FFmpeg is stripped by ffmpeg/build.sh already.
            keepDebugSymbols += "**/libav*.so"
            keepDebugSymbols += "**/libsw*.so"
        }
    }
}

baselineProfile {
    // Generated on request with a device (`./gradlew :app:generateBaselineProfile`), not on every release
    // build; what was generated last is in src/release/generated and goes into every release.
    automaticGenerationDuringBuild = false
    // The startup profile lays the dex out so what the start runs is read first.
    dexLayoutOptimization = true
}

dependencies {
    baselineProfile(projects.baselineprofile)
    implementation(projects.core.coroutines)
    implementation(projects.core.designsystem)
    implementation(projects.core.navigation.impl)
    implementation(projects.core.playback.impl)
    implementation(projects.core.media.impl)
    implementation(projects.feature.home.uiApi)
    implementation(projects.feature.home.uiImpl)
    implementation(projects.feature.videolibrary.uiImpl)
    implementation(projects.feature.audiolibrary.logicImpl)
    implementation(projects.feature.audiolibrary.uiImpl)
    implementation(projects.feature.videoplayer.uiApi)
    implementation(projects.feature.videoplayer.uiImpl)
    implementation(projects.feature.audioplayer.uiApi)
    implementation(projects.feature.audioplayer.uiImpl)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    // Installs the baseline profiles Compose and the other AndroidX libraries ship: their code compiled
    // ahead of time on install, for a faster start and smoother frames, also when sideloaded.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.koin.android)
}
