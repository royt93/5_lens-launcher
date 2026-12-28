package com.mckimquyen.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LoadReleasingKeyTest {
    private val pending = mutableSetOf("k")

    @Test
    fun `a successful load returns its value and frees the key`() = runBlocking {
        assertEquals("icon", loadReleasingKey(pending, "k") { "icon" })
        assertFalse(pending.contains("k"))
    }

    @Test
    fun `a failing load returns null instead of throwing and still frees the key`() = runBlocking {
        assertNull(loadReleasingKey<String>(pending, "k") { throw IllegalStateException("bad icon pack") })
        assertFalse("a stuck key keeps the placeholder forever", pending.contains("k"))
    }

    @Test
    fun `a cancelled load is rethrown and still frees the key`() = runBlocking {
        try {
            loadReleasingKey<String>(pending, "k") { throw CancellationException("detached") }
            fail("cancellation must propagate")
        } catch (expected: CancellationException) {
            assertFalse(pending.contains("k"))
        }
    }
}
