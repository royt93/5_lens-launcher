package com.mckimquyen.ui.settings

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import com.mckimquyen.R
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Cancel runs its own handler and then the dialog's dismiss listener runs again. Both used to call onCancel, which opens the first-launch language sheet,
 * and the second call could not see the first sheet yet because a fragment transaction commits later.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TermsDialogCancelOnceTest {

    private fun show(onAgree: () -> Unit, onCancel: () -> Unit): Pair<SettingsDialogCoordinator, Activity> {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val coordinator = SettingsDialogCoordinator()
        coordinator.showTermsDialog(activity, UtilSettings(RuntimeEnvironment.getApplication()), onAgree, onCancel)
        shadowOf(Looper.getMainLooper()).idle()
        return coordinator to activity
    }

    @Test
    fun cancelOpensTheNextStepOnce() {
        var cancels = 0
        val (coordinator, _) = show(onAgree = {}, onCancel = { cancels++ })
        val dialog = assertNotNull(coordinator.dlgTerms).let { coordinator.dlgTerms!! }

        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Cancel must not call onCancel twice", 1, cancels)
    }

    @Test
    fun agreeStillOpensTheNextStepOnce() {
        var cancels = 0
        var agrees = 0
        val (coordinator, _) = show(onAgree = { agrees++ }, onCancel = { cancels++ })

        coordinator.dlgTerms!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, agrees)
        assertEquals("after Agree the next step still runs exactly once", 1, cancels)
    }

    @Test
    fun aDismissWithoutAButtonStillOpensTheNextStepOnce() {
        var cancels = 0
        val (coordinator, _) = show(onAgree = {}, onCancel = { cancels++ })

        coordinator.dlgTerms!!.dismiss()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, cancels)
    }
}
