plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.core.playback"
}

dependencies {
    api(libs.kotlinx.coroutines.core)
}
