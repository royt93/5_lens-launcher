package com.mckimquyen.util

import com.mckimquyen.model.App

object LensOrder {
    /** For freezing or rotating what a lens shows: an unshown app that never had a number cannot collide, so it stays without one. */
    @JvmStatic
    fun keepNumberedInPlace(shown: List<App>, snapshot: List<App>?, lensId: String): List<App> {
        val shownIds = shown.mapTo(HashSet()) { it.identifier }
        return keepUnshownInPlace(shown, snapshot?.filter { it.orderNumber >= 0 || it.identifier in shownIds }, lensId)
    }

    /**
     * The whole lens in the order to number it when only [shown] was arranged. Numbering just the shown apps 0..n-1 would collide with the stored
     * numbers of the others (hidden, or outside the lens's scope) and shuffle them once they are shown again, so each of those stays right behind
     * the shown app it follows in [snapshot] (or at the head when none comes before it). A list that is not a subset of the snapshot is returned as it stands.
     */
    @JvmStatic
    fun keepUnshownInPlace(shown: List<App>, snapshot: List<App>?, lensId: String): List<App> {
        val shownIds = shown.mapTo(HashSet()) { it.identifier }
        val head = ArrayList<App>()
        val followers = HashMap<String, MutableList<App>>()
        var lastShown: String? = null
        var matched = 0
        for (app in snapshot.orEmpty()) {
            if (app.lensId != lensId) continue
            val previous = lastShown
            if (app.identifier in shownIds) {
                lastShown = app.identifier
                matched++
            } else if (previous == null) {
                head += app
            } else {
                followers.getOrPut(previous) { ArrayList() } += app
            }
        }
        if (shown.isEmpty() || matched != shown.size) return shown
        return head + shown.flatMap { listOf(it) + followers[it.identifier].orEmpty() }
    }
}
