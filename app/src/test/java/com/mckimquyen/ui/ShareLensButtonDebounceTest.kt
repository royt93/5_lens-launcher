package com.mckimquyen.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Two quick taps on "Share lens image" started two exports (ActHome is singleTask, so the second one arrives as a new intent). The click handler must be the debounced one. */
class ShareLensButtonDebounceTest {
    @Test
    fun theShareButtonUsesTheSafeClickListener() {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        val source = sequenceOf(File(wd, "src/main/java/com/mckimquyen/ui/FrmLens.kt"), File(wd, "app/src/main/java/com/mckimquyen/ui/FrmLens.kt")).first { it.isFile }.readText()
        val line = source.lines().first { it.contains("btnShareLens?.setOn") }
        assertTrue("positive control: the button is wired", line.contains("shareLensImage"))
        assertTrue("plain setOnClickListener lets a second tap through: $line", line.contains("SafeClickListener"))
    }
}
