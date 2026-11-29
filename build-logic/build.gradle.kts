plugins {
    `kotlin-dsl`
}

// Types only: the plugins themselves are put on the classpath by the root build.gradle.kts
// (`apply false`), so the conventions apply them by id.
dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "cologne.android.application"
            implementationClass = "com.onthecrow.projectcologne.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "cologne.android.library"
            implementationClass = "com.onthecrow.projectcologne.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "cologne.android.compose"
            implementationClass = "com.onthecrow.projectcologne.buildlogic.AndroidComposeConventionPlugin"
        }
        register("jvmLibrary") {
            id = "cologne.jvm.library"
            implementationClass = "com.onthecrow.projectcologne.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}
