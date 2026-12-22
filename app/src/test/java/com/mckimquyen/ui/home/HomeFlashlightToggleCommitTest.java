package com.mckimquyen.ui.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.view.View;
import android.widget.TextView;

import com.mckimquyen.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class HomeFlashlightToggleCommitTest {

    public static class CameraStubActivity extends Activity {
        static CameraManager cameraManager;
        static boolean cameraPermissionGranted;

        @Override
        public int checkPermission(String permission, int pid, int uid) {
            if (Manifest.permission.CAMERA.equals(permission) && cameraPermissionGranted) {
                return android.content.pm.PackageManager.PERMISSION_GRANTED;
            }
            return super.checkPermission(permission, pid, uid);
        }

        @Override
        public Object getSystemService(String name) {
            return Context.CAMERA_SERVICE.equals(name) ? cameraManager : super.getSystemService(name);
        }
    }

    private static class RecordingHost implements HomeQuickActionHost {
        private final Activity activity;
        private final CharSequence searchText;

        RecordingHost(Activity activity, CharSequence searchText) {
            this.activity = activity;
            this.searchText = searchText;
        }

        @Override public Activity activity() { return activity; }
        @Override public CharSequence searchText() { return searchText; }
        @Override public void hideSearch() { }
        @Override public void refreshWebSearchFallback() { }
    }

    private HomeQuickActionDelegate newDelegate(CameraManager cameraManager) throws Exception {
        return newDelegate(cameraManager, "");
    }

    private HomeQuickActionDelegate newDelegate(CameraManager cameraManager, CharSequence searchText) throws Exception {
        CameraStubActivity.cameraManager = cameraManager;
        CameraStubActivity.cameraPermissionGranted = false;
        Activity activity = Robolectric.buildActivity(CameraStubActivity.class).setup().get();
        HomeQuickActionDelegate delegate = new HomeQuickActionDelegate(new RecordingHost(activity, searchText));
        setField(delegate, "quickActionRow", new View(activity));
        setField(delegate, "quickActionDivider", new View(activity));
        setField(delegate, "tvQuickActionLabel", new TextView(activity));
        setField(delegate, "tvQuickActionValue", new TextView(activity));
        return delegate;
    }

    private static void setFlashlightOn(HomeQuickActionDelegate delegate, boolean on) throws Exception {
        setField(delegate, "flashlightOn", on);
    }

    private static CharSequence valueLabel(HomeQuickActionDelegate delegate) throws Exception {
        Field field = HomeQuickActionDelegate.class.getDeclaredField("tvQuickActionValue");
        field.setAccessible(true);
        return ((TextView) field.get(delegate)).getText();
    }

    private static void setField(HomeQuickActionDelegate delegate, String name, Object value) throws Exception {
        Field field = HomeQuickActionDelegate.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(delegate, value);
    }

    private static boolean flashlightOn(HomeQuickActionDelegate delegate) throws Exception {
        Field field = HomeQuickActionDelegate.class.getDeclaredField("flashlightOn");
        field.setAccessible(true);
        return field.getBoolean(delegate);
    }

    private CameraManager cameraManagerWithFlashCamera() throws CameraAccessException {
        CameraManager cameraManager = mock(CameraManager.class);
        CameraCharacteristics characteristics = mock(CameraCharacteristics.class);
        when(cameraManager.getCameraIdList()).thenReturn(new String[]{"0"});
        when(cameraManager.getCameraCharacteristics("0")).thenReturn(characteristics);
        when(characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)).thenReturn(Boolean.TRUE);
        return cameraManager;
    }

    @Test
    public void aFailedSetTorchModeLeavesTheStateUnchanged() throws Exception {
        CameraManager cameraManager = cameraManagerWithFlashCamera();
        doThrow(new CameraAccessException(CameraAccessException.CAMERA_ERROR))
                .when(cameraManager).setTorchMode(anyString(), anyBoolean());
        HomeQuickActionDelegate delegate = newDelegate(cameraManager);

        delegate.performFlashlightToggle();

        assertFalse("setTorchMode threw; UI state must remain unchanged", flashlightOn(delegate));
    }

    @Test
    public void aSuccessfulSetTorchModeCommitsTheNewState() throws Exception {
        HomeQuickActionDelegate delegate = newDelegate(cameraManagerWithFlashCamera());

        delegate.performFlashlightToggle();

        assertTrue("successful request must update the UI state", flashlightOn(delegate));
    }

    @Test
    public void aFailedTurnOffKeepsTheTorchTrackedAsOn() throws Exception {
        CameraManager cameraManager = cameraManagerWithFlashCamera();
        doThrow(new CameraAccessException(CameraAccessException.CAMERA_IN_USE))
                .when(cameraManager).setTorchMode(anyString(), anyBoolean());
        HomeQuickActionDelegate delegate = newDelegate(cameraManager);
        setFlashlightOn(delegate, true);

        delegate.performFlashlightToggle();

        assertTrue("turn-off failed; the torch is still on, so the tracked state must stay on", flashlightOn(delegate));
    }

    @Test
    public void aRetryAfterAFailedRequestAsksForTheSameStateAndCommitsIt() throws Exception {
        CameraManager cameraManager = cameraManagerWithFlashCamera();
        doThrow(new CameraAccessException(CameraAccessException.CAMERA_IN_USE))
                .doNothing()
                .when(cameraManager).setTorchMode(anyString(), anyBoolean());
        HomeQuickActionDelegate delegate = newDelegate(cameraManager);

        delegate.performFlashlightToggle();
        delegate.performFlashlightToggle();

        verify(cameraManager, times(2)).setTorchMode("0", true);
        assertTrue("the retry succeeded, so the torch is on", flashlightOn(delegate));
    }

    @Test
    public void theRowLabelFollowsTheCommittedStateAfterAFailedTurnOff() throws Exception {
        CameraManager cameraManager = cameraManagerWithFlashCamera();
        doNothing().doThrow(new CameraAccessException(CameraAccessException.CAMERA_IN_USE))
                .when(cameraManager).setTorchMode(anyString(), anyBoolean());
        HomeQuickActionDelegate delegate = newDelegate(cameraManager, "flashlight");
        CameraStubActivity.cameraPermissionGranted = true;
        String on = RuntimeEnvironment.getApplication().getString(R.string.quick_action_flashlight_on);

        delegate.performFlashlightToggle();
        assertEquals("positive control: a successful turn-on shows On", on, valueLabel(delegate).toString());

        delegate.performFlashlightToggle();
        delegate.updateQuickAction("flashlight");

        assertEquals("the turn-off failed, so a later refresh must still show On", on, valueLabel(delegate).toString());
    }
}
