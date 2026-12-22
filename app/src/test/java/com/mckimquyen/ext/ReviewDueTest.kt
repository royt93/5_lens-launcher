package com.mckimquyen.ext

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class ReviewDueTest {
    private val prefs get() = RuntimeEnvironment.getApplication().getSharedPreferences(REVIEW_PREFS_NAME, Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    private fun lastReviewDaysAgo(days: Int) {
        prefs.edit().putLong(KEY_LAST_REVIEW_TIME, NOW - days * DAY).commit()
    }

    @Test
    fun `a missing timestamp is due`() {
        assertTrue(isReviewDue(prefs, NOW, force = false))
    }

    @Test
    fun `a review asked yesterday is not due`() {
        lastReviewDaysAgo(1)
        assertFalse(isReviewDue(prefs, NOW, force = false))
    }

    @Test
    fun `a review asked exactly the minimum interval ago is due`() {
        lastReviewDaysAgo(REVIEW_MIN_INTERVAL_DAYS)
        assertTrue(isReviewDue(prefs, NOW, force = false))
    }

    @Test
    fun `force wins over a recent review`() {
        lastReviewDaysAgo(1)
        assertTrue(isReviewDue(prefs, NOW, force = true))
    }

    @Test
    fun `a wrong-typed timestamp reads as missing instead of throwing`() {
        prefs.edit().putString(KEY_LAST_REVIEW_TIME, "yesterday").commit()
        assertThrows(ClassCastException::class.java) { prefs.getLong(KEY_LAST_REVIEW_TIME, 0L) }
        assertTrue(isReviewDue(prefs, NOW, force = false))
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val NOW = 1_800_000_000_000L
    }
}
