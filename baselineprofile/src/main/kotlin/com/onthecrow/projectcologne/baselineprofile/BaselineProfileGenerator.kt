package com.onthecrow.projectcologne.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's profiles: the code its start runs (the startup profile, which also lays the dex out so
 * that code is read first) and the code of what people do most (the baseline profile), compiled ahead of
 * time on install. `./gradlew :app:generateBaselineProfile` with a device connected writes both into
 * `app/src/release/generated/baselineProfiles`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /** From a cold start to the library shown. */
    @Test
    fun startup() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        grantMediaPermissions()
        pressHome()
        startActivityAndWait()
        allowMediaAccess()
    }

    /** The library browsed and a track played, past the start. */
    @Test
    fun journeys() = rule.collect(packageName = PACKAGE) {
        grantMediaPermissions()
        pressHome()
        startActivityAndWait()
        allowMediaAccess()
        browseAudioLibrary()
        playFirstTrack()
    }
}
