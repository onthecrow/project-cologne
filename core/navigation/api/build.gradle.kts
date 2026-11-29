plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
    alias(libs.plugins.serialization)
}

android {
    namespace = "com.onthecrow.projectcologne.core.navigation"
}

dependencies {
    api(libs.androidx.navigation3.runtime)
    api(libs.kotlinx.serialization.core)
    api(libs.koin.core)
}
