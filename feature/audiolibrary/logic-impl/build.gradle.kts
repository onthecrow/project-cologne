plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.audiolibrary.logic"
}

dependencies {
    api(projects.feature.audiolibrary.logicApi)
    implementation(projects.core.coroutines)
    implementation(projects.core.playback.api)
    implementation(libs.koin.android)
    testImplementation(libs.kotlinx.coroutines.test)
}
