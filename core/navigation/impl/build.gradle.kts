plugins {
    id("cologne.android.library")
    id("cologne.android.compose")
}

android {
    namespace = "com.onthecrow.projectcologne.core.navigation.impl"
}

dependencies {
    api(projects.core.navigation.api)
    implementation(libs.androidx.navigation3.ui)
    // Per-entry ViewModelStore, so koinViewModel() is scoped to its screen.
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
