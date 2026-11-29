// The debug overlay of the players. In release builds nothing provides it data, so it never shows.
plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.core.playback.debug"
}

dependencies {
    api(projects.core.playback.api)
}
