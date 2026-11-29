plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.core.playback.impl"

    lint {
        // The player is built on Media3's unstable API.
        disable += "UnsafeOptInUsageError"
    }
}

dependencies {
    api(projects.core.playback.api)
    implementation(projects.core.coroutines)
    implementation(projects.core.ffmpeg)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.koin.android)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlinx.coroutines.test)
}
