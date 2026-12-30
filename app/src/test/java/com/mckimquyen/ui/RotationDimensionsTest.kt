package com.mckimquyen.ui

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** ActSettings handles rotation itself, so the sizes written for landscape and wide screens must be re-read by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h720dp-port")
class RotationDimensionsTest {

    private fun FrmLens.previewHeight() = requireView().findViewById<View>(R.id.lensViewsSettings).layoutParams.height

    @Test
    fun `the lens preview and the app columns follow a rotation`() {
        val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val lens = FrmLens()
        val apps = FrmApps()
        activity.supportFragmentManager.beginTransaction().add(android.R.id.content, lens).add(android.R.id.content, apps).commitNow()
        fun columns() = (apps.requireView().findViewById<RecyclerView>(R.id.rvApps).layoutManager as GridLayoutManager).spanCount
        fun px(dp: Int) = Math.round(dp * activity.resources.displayMetrics.density)
        assertEquals("positive control: portrait", px(360), lens.previewHeight())
        assertEquals(1, columns())

        RuntimeEnvironment.setQualifiers("w720dp-h360dp-land")
        // What Android does for a screen that declares configChanges: no recreate, only this call.
        activity.onConfigurationChanged(activity.resources.configuration)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(px(240), lens.previewHeight())
        assertEquals(2, columns())
        controller.pause().stop().destroy()
    }
}
