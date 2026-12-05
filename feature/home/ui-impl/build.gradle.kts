plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.home.ui"
}

dependencies {
    implementation(projects.feature.home.uiApi)
    implementation(projects.feature.videolibrary.uiApi)
    implementation(projects.feature.audiolibrary.uiApi)
    implementation(projects.feature.videoplayer.uiApi)
    implementation(projects.feature.audioplayer.uiApi)
    implementation(projects.core.media.api)
    implementation(projects.core.designsystem)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.playback.api)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.koin.compose.viewmodel)
    testImplementation(libs.kotlinx.coroutines.test)
}
