plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.core.coroutines"
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.koin.core)
}
