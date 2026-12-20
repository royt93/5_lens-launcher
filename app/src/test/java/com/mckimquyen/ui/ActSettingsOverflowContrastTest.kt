package com.mckimquyen.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "night")
class ActSettingsOverflowContrastTest {
    @Test fun menuCreationTintsOverflowWithTheResolvedOnPrimaryColor() {
        Robolectric.buildActivity(ActSettings::class.java).use { controller ->
            val activity = controller.get()
            activity.setTheme(R.style.AppTheme_NoActionBar)
            val toolbar = MaterialToolbar(activity)
            activity.toolbar = toolbar
            val icon = requireNotNull(toolbar.overflowIcon)
            icon.setTint(Color.WHITE)

            activity.onCreateOptionsMenu(toolbar.menu)

            val bitmap = Bitmap.createBitmap(icon.intrinsicWidth, icon.intrinsicHeight, Bitmap.Config.ARGB_8888)
            try {
                icon.setBounds(0, 0, bitmap.width, bitmap.height)
                icon.draw(Canvas(bitmap))
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val foreground = pixels.maxBy { Color.alpha(it) }
                assertEquals(MaterialColors.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary), foreground)
            } finally { bitmap.recycle() }
        }
    }
}
