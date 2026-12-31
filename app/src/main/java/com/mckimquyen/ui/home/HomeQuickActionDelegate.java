package com.mckimquyen.ui.home;

import android.Manifest;
import android.app.Activity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import android.os.Build;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.Snackbar;
import com.mckimquyen.R;
import com.mckimquyen.search.ContactSearchResult;
import com.mckimquyen.search.QuickAction;
import com.mckimquyen.search.QuickActionEngine;
import com.mckimquyen.util.UtilSettings;

/** ARCH-002 cluster 2: quick-action row, flashlight, Wi-Fi SSID, DND and contact row of ActHome. */
public final class HomeQuickActionDelegate {
    private final HomeQuickActionHost host;

    private View quickActionRow;
    private View quickActionDivider;
    private TextView tvQuickActionLabel;
    private TextView tvQuickActionValue;
    private View contactActionRow;
    private View contactActionDivider;
    private TextView tvContactResultName;
    private TextView tvContactResultPhone;
    private Button btContactCall;
    private Button btContactMessage;
    private com.mckimquyen.search.ContactSearchController contactSearchController;

    // SEARCH-004: request codes for the permission-gated quick actions. Tests send these literals.
    public static final int REQUEST_CODE_WIFI_SSID = 1002;
    private static final int LOCATION_BUTTON_SDK = 37;
    private static final int LOCATION_BUTTON_HEIGHT_DP = 56;
    private static final int LOCATION_BUTTON_MARGIN_DP = 24;

    private androidx.appcompat.app.AlertDialog disclosure;
    /** The filter changes asynchronously, so its new value can only be read a moment later. */
    private static final long DND_SETTLE_MS = 500L;
    /** The Do Not Disturb page has no public constant; sound settings is the fallback. */
    private static final String ACTION_DND_MODES = "android.settings.ZEN_MODE_SETTINGS";
    private final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable dndCheck;

    /** Stands in for the platform button, which only exists on Android 17 devices. */
    @androidx.annotation.VisibleForTesting
    java.util.function.BiFunction<Activity, java.util.function.Consumer<Boolean>, View> locationButtonFactoryForTest;
    public static final int REQUEST_CODE_CONTACTS = 1003;

    /** What ActHome must do after a permission dialog answered. */
    public enum PermissionAction { REFRESH_QUICK_ACTION, REFRESH_CONTACT, NONE }

    public HomeQuickActionDelegate(HomeQuickActionHost host) {
        this.host = host;
    }

    private Activity activity() {
        return host.activity();
    }

    /**
     * Starts a quick-action intent without ever throwing at the caller. Returns false when nothing handles it or the system refuses it.
     * Google Clock guards SET_TIMER with com.android.alarm.permission.SET_ALARM, which the app does not declare (the manifest permission list is a
     * frozen owner decision, see Build003SafeScopeContractTest), so a refused timer opens the Clock timers screen instead of crashing.
     */
    // ACTION_SHOW_TIMERS is API 26 and minSdk is 25: it is a compile-time string constant, and on API 25 no Clock handles it, so the
    // startActivity below throws ActivityNotFoundException, which is caught. Same pattern as the Settings table in QuickActionEngine.
    @android.annotation.SuppressLint("InlinedApi")
    static boolean startQuickActionIntent(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (SecurityException e) {
            if (android.provider.AlarmClock.ACTION_SET_TIMER.equals(intent.getAction())) {
                try {
                    activity.startActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS));
                    return true;
                } catch (ActivityNotFoundException | SecurityException ignored) {
                    return false;
                }
            }
            return false;
        }
    }

    /** Finds the row views and starts the contact controller (the old ActHome.setupViews lines). */
    public void attach() {
        Activity activity = activity();
        quickActionRow = activity.findViewById(R.id.quickActionRow);
        quickActionDivider = activity.findViewById(R.id.quickActionDivider);
        tvQuickActionLabel = activity.findViewById(R.id.tvQuickActionLabel);
        tvQuickActionValue = activity.findViewById(R.id.tvQuickActionValue);
        contactActionRow = activity.findViewById(R.id.contactActionRow);
        contactActionDivider = activity.findViewById(R.id.contactActionDivider);
        tvContactResultName = activity.findViewById(R.id.tvContactResultName);
        tvContactResultPhone = activity.findViewById(R.id.tvContactResultPhone);
        btContactCall = activity.findViewById(R.id.btContactCall);
        btContactMessage = activity.findViewById(R.id.btContactMessage);
        contactSearchController = com.mckimquyen.search.ContactSearchController.create(
                activity,
                state -> {
                    renderContactSearchState(state);
                    return kotlin.Unit.INSTANCE;
                });
        registerTorchCallback();
    }

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String cameraId, boolean enabled) {
            onTorchStateChanged(cameraId, enabled);
        }
    };
    private CameraManager callbackManager;

    // The torch outlives this activity and the system or another app can flip it, so the real state is read from the system, not remembered.
    private void registerTorchCallback() {
        CameraManager manager = (CameraManager) activity().getSystemService(Context.CAMERA_SERVICE);
        if (manager == null) return;
        callbackManager = manager;
        manager.registerTorchCallback(torchCallback, new android.os.Handler(android.os.Looper.getMainLooper()));
    }

    @androidx.annotation.VisibleForTesting
    void onTorchStateChanged(String cameraId, boolean enabled) {
        if (!cameraId.equals(flashCameraId())) return;
        flashlightOn = enabled;
        if (tvQuickActionValue != null && quickActionRow != null && quickActionRow.getVisibility() == View.VISIBLE) {
            updateQuickAction(host.searchText());
        }
    }

    @androidx.annotation.VisibleForTesting
    boolean isFlashlightOn() {
        return flashlightOn;
    }

    private String flashCameraId() {
        CameraManager manager = (CameraManager) activity().getSystemService(Context.CAMERA_SERVICE);
        if (manager == null) return null;
        try {
            for (String id : manager.getCameraIdList()) {
                Boolean hasFlash = manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) return id;
            }
        } catch (CameraAccessException ignored) {
            // No readable camera list means no torch to track.
        }
        return null;
    }

    /** ActHome.onDestroy lines for the contact controller. */
    public void onDestroy() {
        cancelDndCheck();
        if (disclosure != null) disclosure.dismiss();
        disclosure = null;
        if (callbackManager != null) {
            callbackManager.unregisterTorchCallback(torchCallback);
            callbackManager = null;
        }
        if (contactSearchController != null) {
            contactSearchController.close();
            contactSearchController = null;
        }
    }

    public boolean quickActionRowVisible() {
        return quickActionRow.getVisibility() == View.VISIBLE;
    }

    public boolean contactActionRowVisible() {
        return contactActionRow.getVisibility() == View.VISIBLE;
    }

    /** Body of the old ActHome.onRequestPermissionsResult after super: record the answer, then refresh. */
    public void onPermissionResult(int requestCode, String[] permissions, int[] grantResults) {
        String flagKey = flagKeyFor(requestCode);
        if (flagKey != null) {
            boolean refused = com.mckimquyen.search.PermissionAskedFlags.recordResult(activity(), flagKey, permissions, grantResults,
                    permissionFor(requestCode));
            // No rationale after a refusal means Android will not show its dialog again.
            // Approximate location only: the SSID stays unreadable and the row is not offered again, so this is the way back too.
            boolean approximateOnly = requestCode == REQUEST_CODE_WIFI_SSID && isAnyGranted(grantResults);
            if (refused && (approximateOnly || !ActivityCompat.shouldShowRequestPermissionRationale(activity(), permissionFor(requestCode)))) {
                offerAppSettings();
            }
        }
        switch (routePermissionResult(requestCode, isGranted(grantResults))) {
            case REFRESH_QUICK_ACTION:
                updateQuickAction(host.searchText());
                break;
            case REFRESH_CONTACT:
                updateContactAction(host.searchText());
                break;
            default:
                break;
        }
    }

    private static boolean isAnyGranted(int[] grantResults) {
        for (int result : grantResults) if (result == PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }

    private void offerAppSettings() {
        Activity activity = activity();
        Snackbar.make(activity.findViewById(android.R.id.content), R.string.permission_blocked_message, Snackbar.LENGTH_LONG)
                .setAction(R.string.permission_blocked_open_settings, v -> com.mckimquyen.ext.ContextKt.launchSystemSetting(activity, activity.getPackageName()))
                .show();
    }

    public static PermissionAction routePermissionResult(int requestCode, boolean granted) {
        if (requestCode == REQUEST_CODE_WIFI_SSID) {
            return PermissionAction.REFRESH_QUICK_ACTION;
        } else if (requestCode == REQUEST_CODE_CONTACTS) {
            return PermissionAction.REFRESH_CONTACT;
        }
        return PermissionAction.NONE;
    }

    /** SharedPreferences key remembering that this permission was already asked; null for an unknown code. */
    public static String flagKeyFor(int requestCode) {
        if (requestCode == REQUEST_CODE_WIFI_SSID) return UtilSettings.KEY_WIFI_SSID_PERMISSION_REQUESTED;
        if (requestCode == REQUEST_CODE_CONTACTS) return UtilSettings.KEY_CONTACTS_PERMISSION_REQUESTED;
        return null;
    }

    /** The permission whose answer decides the flag; null for an unknown code. */
    public static String permissionFor(int requestCode) {
        if (requestCode == REQUEST_CODE_WIFI_SSID) return Manifest.permission.ACCESS_FINE_LOCATION;
        if (requestCode == REQUEST_CODE_CONTACTS) return Manifest.permission.READ_CONTACTS;
        return null;
    }

    /** True only when the first result exists and is PERMISSION_GRANTED (an empty result array is a denial). */
    public static boolean isGranted(int[] grantResults) {
        return grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean nextTorchState(boolean current) {
        return !current;
    }

    public static int onOffLabelRes(boolean on) {
        return on ? R.string.quick_action_flashlight_on : R.string.quick_action_flashlight_off;
    }

    /**
     * SEARCH-004: CameraManager.setTorchMode() has no getter, so the state is mirrored from the torch callback
     * (which also reports a torch another app or the system switched).
     */
    private boolean flashlightOn = false;

    /**
     * SEARCH-002: show/hide/populate the calculator/unit-conversion/timer/battery%/settings
     * quick-action row above the normal app results, based on what the typed query resolves to.
     */
    public void updateQuickAction(CharSequence query) {
        QuickAction action = QuickActionEngine.resolve(activity(), query);
        boolean show = action != null;
        quickActionRow.setVisibility(show ? View.VISIBLE : View.GONE);
        quickActionDivider.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            quickActionRow.setOnClickListener(null);
            return;
        }

        if (action instanceof QuickAction.Info info) {
            tvQuickActionLabel.setText(info.getLabel());
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tvQuickActionValue.setText(info.getValue());
            quickActionRow.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) activity().getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText(info.getLabel(), info.getValue()));
                Toast.makeText(activity(), info.getValue(), Toast.LENGTH_SHORT).show();
            });
        } else if (action instanceof QuickAction.Action quickAction) {
            tvQuickActionLabel.setText(quickAction.getLabel());
            // UI-016: was empty - the row looked like dead space with nothing on the right,
            // compounding why this row read as "not working" (it did; it was just too
            // understated to notice). A trailing chevron signals "this opens something" the
            // same way a tappable list row conventionally does.
            tvQuickActionValue.setText("");
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    0, 0, R.drawable.ic_arrow_forward_24dp, 0);
            quickActionRow.setOnClickListener(v -> {
                if (startQuickActionIntent(activity(), quickAction.getIntent())) {
                    host.hideSearch();
                } else {
                    Toast.makeText(activity(), R.string.error_app_not_found, Toast.LENGTH_SHORT).show();
                }
            });
        } else if (action instanceof QuickAction.FlashlightToggle toggle) {
            tvQuickActionLabel.setText(toggle.getLabel());
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tvQuickActionValue.setText(onOffLabelRes(flashlightOn));
            quickActionRow.setOnClickListener(v -> performFlashlightToggle());
        } else if (action instanceof QuickAction.WifiSsidPermissionRequest permissionRequest) {
            tvQuickActionLabel.setText(permissionRequest.getLabel());
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tvQuickActionValue.setText(R.string.quick_action_tap_to_allow);
            quickActionRow.setOnClickListener(v -> explainThenRequestLocation());
        } else if (action instanceof QuickAction.DndAccessRequest dndRequest) {
            tvQuickActionLabel.setText(dndRequest.getLabel());
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tvQuickActionValue.setText(dndRequest.getPreviouslyRequested()
                    ? R.string.quick_action_dnd_denied
                    : R.string.quick_action_tap_to_allow);
            quickActionRow.setOnClickListener(v -> openDndAccessSettings());
        } else if (action instanceof QuickAction.DndToggle dndToggle) {
            tvQuickActionLabel.setText(dndToggle.getLabel());
            tvQuickActionValue.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tvQuickActionValue.setText(onOffLabelRes(dndToggle.isOn()));
            quickActionRow.setOnClickListener(v -> performDndToggle(dndToggle.isOn()));
        }
    }

    public void performFlashlightToggle() {
        CameraManager cameraManager = (CameraManager) activity().getSystemService(Context.CAMERA_SERVICE);
        try {
            String torchCameraId = flashCameraId();
            if (torchCameraId == null) {
                Toast.makeText(activity(), R.string.error_no_flashlight, Toast.LENGTH_SHORT).show();
                return;
            }
            boolean nextState = nextTorchState(flashlightOn);
            cameraManager.setTorchMode(torchCameraId, nextState);
            flashlightOn = nextState;
            updateQuickAction(host.searchText());
        } catch (CameraAccessException | SecurityException e) {
            Toast.makeText(activity(), R.string.error_no_flashlight, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestWifiSsidPermission() {
        // Android 12+ requires requesting ACCESS_COARSE_LOCATION alongside FINE (lint
        // CoarseFineLocation) - the user may grant only coarse, in which case
        // QuickActionEngine.resolveWifiSsid still won't read the SSID (needs FINE specifically)
        // and silently falls through, same as an outright denial.
        ActivityCompat.requestPermissions(
                activity(),
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                REQUEST_CODE_WIFI_SSID
        );
    }

    /**
     * SEARCH-007: DND special access has no requestPermissions() callback - the only way to grant
     * it is this Settings screen, and the only way to detect the result is re-checking
     * isNotificationPolicyAccessGranted() next time the row renders, which onResume() does below.
     */
    void openDndAccessSettings() {
        com.mckimquyen.search.PermissionAskedFlags.markAsked(activity(), UtilSettings.KEY_DND_PERMISSION_REQUESTED);
        if (!startQuickActionIntent(activity(), new Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))) {
            Toast.makeText(activity(), R.string.error_app_not_found, Toast.LENGTH_SHORT).show();
        }
    }

    private void performDndToggle(boolean currentlyOn) {
        android.app.NotificationManager notificationManager =
                (android.app.NotificationManager) activity().getSystemService(Context.NOTIFICATION_SERVICE);
        if (!notificationManager.isNotificationPolicyAccessGranted()) {
            // Access was revoked externally between resolve() and this tap - fall back to the
            // request flow instead of crashing on setInterruptionFilter's SecurityException.
            openDndAccessSettings();
            return;
        }
        notificationManager.setInterruptionFilter(currentlyOn
                ? android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                : android.app.NotificationManager.INTERRUPTION_FILTER_NONE);
        updateQuickAction(host.searchText());
        cancelDndCheck();
        dndCheck = () -> {
            if (activity().isFinishing() || activity().isDestroyed()) return;
            updateQuickAction(host.searchText());
            // Android 15+ only lifts this app's own rule: Do Not Disturb set by the system stays on.
            if (currentlyOn && notificationManager.getCurrentInterruptionFilter()
                    != android.app.NotificationManager.INTERRUPTION_FILTER_ALL) {
                openDndModes();
            }
        };
        mainHandler.postDelayed(dndCheck, DND_SETTLE_MS);
    }

    private void openDndModes() {
        if (!startQuickActionIntent(activity(), new Intent(ACTION_DND_MODES))) {
            startQuickActionIntent(activity(), new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS));
        }
    }

    private void cancelDndCheck() {
        if (dndCheck != null) mainHandler.removeCallbacks(dndCheck);
        dndCheck = null;
    }

    public void updateContactAction(CharSequence query) {
        if (contactSearchController != null) {
            contactSearchController.onQueryChanged(query);
        }
    }

    private void renderContactSearchState(com.mckimquyen.search.ContactSearchUiState state) {
        if (activity().isFinishing() || activity().isDestroyed()) return;
        if (state instanceof com.mckimquyen.search.ContactSearchUiState.Result) {
            ContactSearchResult contact = ((com.mckimquyen.search.ContactSearchUiState.Result) state).getContact();
            contactActionRow.setVisibility(View.VISIBLE);
            contactActionDivider.setVisibility(View.VISIBLE);
            btContactCall.setText(R.string.contact_search_call);
            btContactMessage.setVisibility(View.VISIBLE);
            tvContactResultName.setText(contact.getDisplayName());
            tvContactResultPhone.setText(contact.getPhoneNumber());
            contactActionRow.setContentDescription(activity().getString(R.string.search_open_contact, contact.getDisplayName()));
            contactActionRow.setOnClickListener(v -> startContactIntent(contact.dialIntent()));
            btContactCall.setOnClickListener(v -> startContactIntent(contact.dialIntent()));
            btContactMessage.setOnClickListener(v -> startContactIntent(contact.messageIntent()));
        } else if (state instanceof com.mckimquyen.search.ContactSearchUiState.PermissionRequest) {
            contactActionRow.setVisibility(View.VISIBLE);
            contactActionDivider.setVisibility(View.VISIBLE);
            tvContactResultName.setText(R.string.contact_search_permission_label);
            tvContactResultPhone.setText(R.string.contact_search_permission_rationale);
            contactActionRow.setContentDescription(activity().getString(R.string.contact_search_permission_rationale));
            btContactCall.setText(R.string.contact_search_allow);
            btContactMessage.setVisibility(View.GONE);
            contactActionRow.setOnClickListener(v -> explainThenRequestContacts());
            btContactCall.setOnClickListener(v -> explainThenRequestContacts());
        } else {
            contactActionRow.setVisibility(View.GONE);
            contactActionDivider.setVisibility(View.GONE);
            contactActionRow.setOnClickListener(null);
            btContactCall.setOnClickListener(null);
            btContactMessage.setOnClickListener(null);
        }
        host.refreshWebSearchFallback();
    }

    /** What is read and why, and a yes, before the system dialog (Play User Data policy). */
    private void explainThenRequestContacts() {
        showDisclosure(explanation(R.string.permission_disclosure_contacts_message)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> requestContactsPermission()));
    }

    private void explainThenRequestLocation() {
        MaterialAlertDialogBuilder builder = explanation(R.string.permission_disclosure_location_message);
        if (locationButtonFactoryForTest == null && Build.VERSION.SDK_INT < LOCATION_BUTTON_SDK) {
            showDisclosure(builder.setPositiveButton(android.R.string.ok, (dialog, which) -> requestWifiSsidPermission()));
            return;
        }
        // Android 17: the system button is the yes, and it grants by itself.
        View button = locationButtonFactoryForTest != null
                ? locationButtonFactoryForTest.apply(activity(), this::onLocationButtonResult)
                : new SystemLocationButton(activity(), granted -> {
                    onLocationButtonResult(granted);
                    return kotlin.Unit.INSTANCE;
                });
        float density = activity().getResources().getDisplayMetrics().density;
        int margin = Math.round(LOCATION_BUTTON_MARGIN_DP * density);
        FrameLayout holder = new FrameLayout(activity());
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(LOCATION_BUTTON_HEIGHT_DP * density));
        params.setMargins(margin, margin / 2, margin, 0);
        holder.addView(button, params);
        showDisclosure(builder.setView(holder));
    }

    /** The explanation belongs to the search row: left open it would still ask after the user went elsewhere. */
    public void onSearchClosed() {
        cancelDndCheck();
        if (disclosure != null) disclosure.dismiss();
    }

    private void onLocationButtonResult(Boolean granted) {
        if (disclosure != null) disclosure.dismiss();
        if (granted == null) {
            Toast.makeText(activity(), R.string.location_button_unavailable, Toast.LENGTH_LONG).show();
        } else if (granted) {
            updateQuickAction(host.searchText());
        } else {
            // Android stops showing its own prompt after repeated refusals, so this is the way back.
            offerAppSettings();
        }
    }

    private MaterialAlertDialogBuilder explanation(int message) {
        return new MaterialAlertDialogBuilder(activity(), R.style.MaterialYouDialogTheme)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null);
    }

    private void showDisclosure(MaterialAlertDialogBuilder builder) {
        if (disclosure != null) disclosure.dismiss();
        disclosure = builder.show();
    }

    private void requestContactsPermission() {
        ActivityCompat.requestPermissions(
                activity(),
                new String[]{Manifest.permission.READ_CONTACTS},
                REQUEST_CODE_CONTACTS
        );
    }

    void startContactIntent(Intent intent) {
        if (startQuickActionIntent(activity(), intent)) {
            host.hideSearch();
        } else {
            Toast.makeText(activity(), R.string.error_app_not_found, Toast.LENGTH_SHORT).show();
        }
    }
}
