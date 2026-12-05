plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.library.logic"
}

dependencies {
    api(projects.feature.library.logicApi)
    implementation(projects.core.coroutines)
    implementation(projects.core.playback.api)
    implementation(libs.androidx.core.ktx)
    implementation(libs.koin.android)
    testImplementation(libs.kotlinx.coroutines.test)
}
