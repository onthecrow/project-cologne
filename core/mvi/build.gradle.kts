plugins {
    id("cologne.android.library")
}

android {
    namespace = "com.onthecrow.projectcologne.core.mvi"
}

dependencies {
    api(libs.androidx.lifecycle.viewmodel)
    api(libs.kotlinx.coroutines.core)
}
