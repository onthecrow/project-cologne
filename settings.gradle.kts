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
include(":core:media:api")
include(":core:media:impl")
include(":feature:home:ui-api")
include(":feature:home:ui-impl")
include(":feature:videolibrary:ui-api")
include(":feature:videolibrary:ui-impl")
include(":feature:audiolibrary:logic-api")
include(":feature:audiolibrary:logic-impl")
include(":feature:audiolibrary:ui-api")
include(":feature:audiolibrary:ui-impl")
include(":feature:videoplayer:ui-api")
include(":feature:videoplayer:ui-impl")
include(":feature:audioplayer:ui-api")
include(":feature:audioplayer:ui-impl")
