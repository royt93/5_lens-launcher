package com.mckimquyen.adt

import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.mckimquyen.model.App
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdapterFullRebindTest {
    private fun RecyclerView.Adapter<*>.countChanges(): IntArray {
        val counts = IntArray(1)
        registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { counts[0]++ }
        })
        return counts
    }

    @Test
    fun `changing the compact row actions flag rebinds every row once`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val adapter = AppAdapter(context, mutableListOf(App(label = "A", packageName = "pkg.a", name = "Main")))
        val changes = adapter.countChanges()

        adapter.setCompactRowActions(true)
        adapter.setCompactRowActions(true)

        assertEquals(1, changes[0])
    }

    @Test
    fun `changing the locked lens ids rebinds every page once`() {
        val adapter = LensPagerAdapter { _, _ -> }
        val changes = adapter.countChanges()

        adapter.setLockedLensIds(setOf("private"))
        adapter.setLockedLensIds(setOf("private"))

        assertEquals(1, changes[0])
    }
}
