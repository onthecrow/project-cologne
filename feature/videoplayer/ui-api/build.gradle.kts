plugins {
    id("cologne.android.library")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.projectcologne.videoplayer.ui.api"
}

dependencies {
    api(projects.core.navigation.api)
}
