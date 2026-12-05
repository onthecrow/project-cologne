// The device's media files: the system media library, single files by their address, and the pinned
// files of debug builds.
plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.core.media.impl"
}

dependencies {
    api(projects.core.media.api)
    implementation(projects.core.coroutines)
    implementation(libs.androidx.core.ktx)
    implementation(libs.koin.android)
    testImplementation(libs.kotlinx.coroutines.test)
}
