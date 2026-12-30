package com.mckimquyen.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostAdNavigationTest {

    private val received = mutableListOf<PostAdTarget>()
    private val screen = PostAdNavigation.Listener { received += it }

    @After
    fun tearDown() {
        val sink = PostAdNavigation.Listener { }
        PostAdNavigation.attach(sink, nowMs = 0L)
        PostAdNavigation.detach(sink)
    }

    @Test
    fun `target dispatched with no live screen is handed over when one attaches`() {
        PostAdNavigation.dispatch(PostAdTarget.ABOUT, nowMs = 1_000L)

        assertEquals(PostAdTarget.ABOUT, PostAdNavigation.attach(screen, nowMs = 2_000L))
    }

    @Test
    fun `waiting target is handed over only once`() {
        PostAdNavigation.dispatch(PostAdTarget.HOME, nowMs = 1_000L)
        PostAdNavigation.attach(screen, nowMs = 1_500L)

        assertNull(PostAdNavigation.attach(screen, nowMs = 1_600L))
    }

    @Test
    fun `target dispatched while a screen is live goes straight to it`() {
        assertNull(PostAdNavigation.attach(screen, nowMs = 0L))

        PostAdNavigation.dispatch(PostAdTarget.HOME, nowMs = 5_000L)

        assertEquals(listOf(PostAdTarget.HOME), received)
        assertNull(PostAdNavigation.attach(screen, nowMs = 5_001L))
    }

    @Test
    fun `stale waiting target is dropped`() {
        PostAdNavigation.dispatch(PostAdTarget.ABOUT, nowMs = 1_000L)

        assertNull(PostAdNavigation.attach(screen, nowMs = 1_000L + POST_AD_PENDING_TTL_MS))
    }

    @Test
    fun `detached screen no longer receives targets`() {
        PostAdNavigation.attach(screen, nowMs = 0L)
        PostAdNavigation.detach(screen)

        PostAdNavigation.dispatch(PostAdTarget.ABOUT, nowMs = 10L)

        assertEquals(emptyList<PostAdTarget>(), received)
        assertEquals(PostAdTarget.ABOUT, PostAdNavigation.attach(screen, nowMs = 20L))
    }

    @Test
    fun `detaching an old screen does not unregister the new one`() {
        val old = PostAdNavigation.Listener { }
        PostAdNavigation.attach(old, nowMs = 0L)
        PostAdNavigation.attach(screen, nowMs = 1L)
        PostAdNavigation.detach(old)

        PostAdNavigation.dispatch(PostAdTarget.HOME, nowMs = 2L)

        assertEquals(listOf(PostAdTarget.HOME), received)
    }
}
