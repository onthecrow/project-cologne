plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.projectcologne.audioplayer.ui.api"
}

dependencies {
    api(projects.core.navigation.api)
}
