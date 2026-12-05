rootProject.name = "ProjectCologne"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":app")
include(":baselineprofile")
include(":core:coroutines")
include(":core:mvi")
include(":core:navigation:api")
include(":core:navigation:impl")
include(":core:designsystem")
include(":core:ffmpeg")
include(":core:playback:api")
include(":core:playback:impl")
include(":core:playback:debug")
include(":feature:library:logic-api")
include(":feature:library:logic-impl")
include(":feature:library:ui-api")
include(":feature:library:ui-impl")
include(":feature:videoplayer:ui-api")
include(":feature:videoplayer:ui-impl")
include(":feature:audioplayer:ui-api")
include(":feature:audioplayer:ui-impl")
