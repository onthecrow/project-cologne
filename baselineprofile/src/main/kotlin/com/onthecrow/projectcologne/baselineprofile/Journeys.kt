package com.onthecrow.projectcologne.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/** The app as installed by the plugin: the release build, not the debug one with its suffix. */
internal const val PACKAGE = "com.onthecrow.projectcologne"

private const val WAIT_MS = 5_000L

/** A track's line under its name in the library: "0:04 · 2.8 MB". */
private val TRACK_DETAILS: BySelector = By.text(Pattern.compile("""\d+:\d\d.*"""))

/** The system's allow buttons, by their ids where it has them, else by their words. */
private val ALLOW_BY_ID: BySelector = By.res(Pattern.compile(""".*:id/permission_allow(_all|_foreground_only)?_button"""))
private val ALLOW_BY_TEXT: BySelector = By.text(Pattern.compile("""(?i)allow( all)?"""))

/**
 * Taps "allow" on whatever permission dialogs are up, a few in a row: the device's own way, as some
 * (OnePlus, Xiaomi) refuse permissions granted from the shell.
 */
private fun MacrobenchmarkScope.allowDialogs() {
    repeat(3) {
        val allow = device.wait(Until.findObject(ALLOW_BY_ID), 2_000) ?: device.findObject(ALLOW_BY_TEXT) ?: return
        allow.click()
        device.waitForIdle()
    }
}

/**
 * The library may be read: granted from the shell where the device allows it, else by the app's own
 * button and the system's dialogs, as a person would.
 */
internal fun MacrobenchmarkScope.grantMediaPermissions() {
    listOf(
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.POST_NOTIFICATIONS",
    ).forEach { permission -> device.executeShellCommand("pm grant $PACKAGE $permission") }
}

/** After the start: the app's own request for the library answered, if it is up. */
internal fun MacrobenchmarkScope.allowMediaAccess() {
    val button = device.wait(Until.findObject(By.text("Allow access")), 2_000) ?: return
    button.click()
    allowDialogs()
}

/** The library: its audio tab, the list scrolled down and back. */
internal fun MacrobenchmarkScope.browseAudioLibrary() {
    device.wait(Until.hasObject(By.text("Audio")), WAIT_MS)
    device.findObject(By.text("Audio"))?.click()
    device.wait(Until.hasObject(TRACK_DETAILS), WAIT_MS)
    val list = device.findObject(By.scrollable(true)) ?: return
    // Clear of the system's gesture areas at the edges.
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}

/**
 * A track opened from the list and played a while: the player, its artwork, waveform, controls and
 * lyric line; the next track; the lyrics mode and back, when the track has a line to open it by.
 */
internal fun MacrobenchmarkScope.playFirstTrack() {
    val track = device.wait(Until.findObject(TRACK_DETAILS), WAIT_MS) ?: return
    track.click()
    // The player is up once its play/pause button is.
    device.wait(Until.hasObject(By.desc(Pattern.compile("Pause|Play"))), WAIT_MS)
    // Playing may ask to show its notification.
    allowDialogs()
    // Some playback: the record turns, the waveform fills, the lyric line changes.
    Thread.sleep(3_000)
    device.findObject(By.desc("Next"))?.click()
    Thread.sleep(2_000)
    device.waitForIdle()
    openLyricsAndBack()
    device.pressBack()
    device.waitForIdle()
}

/** Into the lyrics by the line over the title, a while there, and back. */
private fun MacrobenchmarkScope.openLyricsAndBack() {
    val line = device.wait(Until.findObject(By.res("lyric_line")), 2_000) ?: return
    line.click()
    Thread.sleep(2_000)
    device.waitForIdle()
    device.pressBack()
    Thread.sleep(1_500)
    device.waitForIdle()
}
