plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.audioplayer.ui"
}

dependencies {
    implementation(projects.feature.audioplayer.uiApi)
    implementation(projects.core.designsystem)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.playback.api)
    implementation(projects.core.playback.debug)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.koin.compose.viewmodel)
    testImplementation(libs.kotlinx.coroutines.test)
}
