plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.audiolibrary.ui"
}

dependencies {
    api(projects.feature.audiolibrary.uiApi)
    implementation(projects.feature.audiolibrary.logicApi)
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
