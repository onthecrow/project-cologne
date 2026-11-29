plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.library.ui"
}

dependencies {
    implementation(projects.feature.library.uiApi)
    implementation(projects.feature.library.logicApi)
    implementation(projects.feature.videoplayer.uiApi)
    implementation(projects.feature.audioplayer.uiApi)
    implementation(projects.core.designsystem)
    implementation(projects.core.mvi)
    implementation(projects.core.navigation.api)
    implementation(projects.core.playback.api)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.koin.compose.viewmodel)
    testImplementation(libs.kotlinx.coroutines.test)
}
