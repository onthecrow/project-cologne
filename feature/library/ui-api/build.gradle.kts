plugins {
    id("cologne.android.library")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.projectcologne.library.ui.api"
}

dependencies {
    api(projects.core.navigation.api)
}
