package com.mckimquyen.ui.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class HomeFlashlightToggleCommitTest {

    public static class CameraStubActivity extends Activity {
        static CameraManager cameraManager;

        @Override
        public Object getSystemService(String name) {
            return Context.CAMERA_SERVICE.equals(name) ? cameraManager : super.getSystemService(name);
        }
    }

    private static class RecordingHost implements HomeQuickActionHost {
        private final Activity activity;

        RecordingHost(Activity activity) {
            this.activity = activity;
        }

        @Override public Activity activity() { return activity; }
        @Override public CharSequence searchText() { return ""; }
        @Override public void hideSearch() { }
        @Override public void refreshWebSearchFallback() { }
    }

    private HomeQuickActionDelegate newDelegate(CameraManager cameraManager) throws Exception {
        CameraStubActivity.cameraManager = cameraManager;
        Activity activity = Robolectric.buildActivity(CameraStubActivity.class).setup().get();
        HomeQuickActionDelegate delegate = new HomeQuickActionDelegate(new RecordingHost(activity));
        setField(delegate, "quickActionRow", new View(activity));
        setField(delegate, "quickActionDivider", new View(activity));
        return delegate;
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
}
