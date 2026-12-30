package com.mckimquyen.util

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatDelegate.NightMode
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.mckimquyen.BuildConfig
import com.mckimquyen.enums.BackgroundMode
import com.mckimquyen.enums.LauncherMode
import com.mckimquyen.enums.SortType
import com.mckimquyen.model.LensOpticalProfile
import com.mckimquyen.model.LensPhysicsBackup
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.OpticalCustomPreset
import com.mckimquyen.model.EdgeSwipeMode
import com.mckimquyen.ui.settings.ResetSnapshot
import kotlin.math.roundToInt

/**
 * Utility class để quản lý SharedPreferences settings
 *
 * Fix: 4.4 - Sử dụng Application Context thay vì Activity Context để tránh memory leak
 */
data class LensAppSettingsBackup(
    val lensId: String,
    val scope: LensAppScope,
    val selectedAppIds: Set<String>,
    val frozen: Boolean,
    val temporarilyHiddenAppIds: Set<String> = emptySet(),
    /** DB-007: null = legacy backup, leave device physics untouched. */
    val physics: LensPhysicsBackup? = null
)

/** FISH-036: kết quả áp một optical profile vào SharedPreferences. */
enum class OpticalProfileApplyResult { APPLIED, FAILED_RESTORED, RESTORE_FAILED }

data class WorkspacePreferencesSnapshot(
    val values: Map<String, Any>,
    val activeLensId: String?,
    val collapsedGroupNames: Set<String>
)

class UtilSettings(context: Context) {
    // Sử dụng Application Context thay vì giữ Activity Context để tránh memory leak
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(appContext)

    init {
        initializeIconSizeDefault()
    }

    companion object {
        const val DEFAULT_ICON_SIZE = 18.0f

        // Auto-detected default icon size: DEFAULT_ICON_SIZE was tuned on a ~360dp-wide phone;
        // scale it by the device's smallestScreenWidthDp so a first run on a tablet/foldable
        // doesn't get a phone-sized icon by coincidence. Only used when KEY_ICON_SIZE has never
        // been saved - once the user picks (or resets to) a value, that value always wins.
        private const val ICON_SIZE_BASELINE_SWDP = 360

        @JvmStatic
        fun calculateAutoDefaultIconSize(smallestScreenWidthDp: Int): Float =
            (DEFAULT_ICON_SIZE * smallestScreenWidthDp / ICON_SIZE_BASELINE_SWDP)
                .roundToInt()
                .toFloat()
                .coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE.toFloat() + MIN_ICON_SIZE)
        const val DEFAULT_DISTORTION_FACTOR = 2.5f
        const val DEFAULT_SCALE_FACTOR = 1.0f
        const val DEFAULT_ANIMATION_TIME: Long = 200
        const val DEFAULT_VIBRATE_APP_HOVER = false
        const val DEFAULT_VIBRATE_APP_LAUNCH = true
        // FISH-017: shared by the hover and launch haptics. Stored as an enum ordinal.
        val DEFAULT_HAPTIC_INTENSITY = HapticIntensity.DEFAULT.ordinal
        const val DEFAULT_SHOW_NAME_APP_HOVER = true
        const val DEFAULT_SHOW_TOUCH_SELECTION = false
        const val DEFAULT_SHOW_NEW_APP_TAG = true
        const val DEFAULT_SHOW_NOTIFICATION_BADGES = true
        const val DEFAULT_SHOW_SEARCH_BAR = true
        // FEAT-005: off by default, no behavior change for existing users.
        const val DEFAULT_KEEP_SCREEN_ON = false
        // FISH-007: depth-of-field blur is opt-in (owner decision), off by default.
        const val DEFAULT_DEPTH_OF_FIELD = false
        // FISH-034: rim vignette is opt-in, off by default.
        const val DEFAULT_LENS_VIGNETTE = false
        const val DEFAULT_FOCUS_PEAKING = false
        const val DEFAULT_CHROMATIC_ABERRATION = false
        const val DEFAULT_LENS_INERTIA = false
        // FISH-044: focus snap-to-icon is opt-in, off by default.
        const val DEFAULT_FOCUS_SNAP = false
        // FISH-046: hover magnify is opt-in, off by default.
        const val DEFAULT_FOCUS_MAGNIFY = false
        // FISH-047: faint name labels for the icons next to the selected one are opt-in, off by default.
        const val DEFAULT_NEIGHBOUR_LABELS = false
        // FISH-048: a dot on recently opened apps while dragging is opt-in, off by default.
        const val DEFAULT_RECENT_DOTS = false
        // FISH-026: damped lens overscroll is enabled by default.
        const val DEFAULT_LENS_ELASTIC_OVERSCROLL = true
        // FISH-033: tilt parallax is opt-in (motion sickness and battery risk), off by default.
        const val DEFAULT_TILT_PARALLAX = false
        // FISH-006: Smart Focus Lite is opt-in, off by default.
        const val DEFAULT_SMART_FOCUS_BIAS = false
        // UI-012: each SEARCH-002 quick-action type can be individually toggled off; all on by
        // default so this is purely additive for existing users.
        const val DEFAULT_QUICK_ACTION_ENABLED = true
        const val DEFAULT_BACKGROUND = "Wallpaper"
        const val DEFAULT_BACKGROUND_COLOR = "#FFF8BBD0"
        const val DEFAULT_HIGHLIGHT_COLOR = "#FFF50057"
        const val DEFAULT_HIGHLIGHT_COLOR_INT = 0xFFF50057.toInt()
        const val DEFAULT_BACKGROUND_COLOR_INT = 0xFFF8BBD0.toInt()
        // PREF-001: a stable, never-displayed sentinel - not the translated "Default Icon Pack"
        // label - so switching device/app language can never desync it from what's persisted.
        const val DEFAULT_ICON_PACK_LABEL_NAME = "__default_icon_pack__"
        const val KEY_ICON_PACK_PACKAGE_NAME = "icon_pack_package_name"
        const val DEFAULT_ICON_PACK_PACKAGE_NAME = ""
        const val DEFAULT_SORT_TYPE = 0
        val DEFAULT_SORT_TYPE_ENUM: SortType = SortType.entries[DEFAULT_SORT_TYPE]
        val DEFAULT_BACKGROUND_MODE = BackgroundMode.WALLPAPER
        const val DEFAULT_NIGHT_MODE = AppCompatDelegate.MODE_NIGHT_NO

        // These values are for the progress bars, their real values = (MAX_VALUE / INTERVAL (eg. 2)) + MIN_VALUE
        const val MAX_ICON_SIZE = 45
        const val MAX_DISTORTION_FACTOR = 9
        const val MAX_SCALE_FACTOR = 5
        const val MAX_ANIMATION_TIME = 600
        const val SHOW_NEW_APP_TAG_DURATION =
            12 * 60 * 60 * 1000 /* An app has the new tag for twelve hours. If openCount >= 1, the new tag is not drawn. */
        const val MIN_ICON_SIZE = 10.0f
        const val MIN_DISTORTION_FACTOR = 0.5f
        const val MIN_SCALE_FACTOR = 1.0f
        const val MIN_ANIMATION_TIME: Long = 100
        const val DEFAULT_FLOAT = Float.MIN_VALUE
        const val DEFAULT_LONG = Long.MIN_VALUE
        const val DEFAULT_BOOLEAN = false
        const val DEFAULT_STRING = ""
        const val KEY_ICON_SIZE = "min_icon_size"
        const val KEY_DISTORTION_FACTOR = "distortion_factor"
        // FISH-012: a pinch adjustment survives here from the instant the gesture ends until the
        // user answers the confirmation Snackbar (Save or dismiss) - both of which clear it. A
        // leftover value found on the next bind means the process died before the user answered.
        const val KEY_PENDING_DISTORTION_FACTOR = "pending_distortion_factor"
        // FISH-013: auto-export request survives here if process dies before export resolves.
        const val KEY_PENDING_AUTO_EXPORT_LENS = "pending_auto_export_lens"
        const val KEY_PENDING_AUTO_EXPORT_LENS_AT = "pending_auto_export_lens_at"
        const val PENDING_AUTO_EXPORT_MAX_AGE_MS = 10L * 60L * 1000L
        const val KEY_SCALE_FACTOR = "scale_factor"
        const val KEY_ANIMATION_TIME = "animation_time"
        // FISH-015: the single user-saved "Custom" preset slot. Distortion follows
        // KEY_DISTORTION_FACTOR's existing per-lens split (via lensKey()); scale/animation-time
        // follow KEY_SCALE_FACTOR/KEY_ANIMATION_TIME's existing global scope - same split the
        // fixed Gentle/Standard/Snappy presets already use for these three fields.
        const val KEY_CUSTOM_DISTORTION_FACTOR = "custom_distortion_factor"
        const val KEY_CUSTOM_SCALE_FACTOR = "custom_scale_factor"
        const val KEY_CUSTOM_ANIMATION_TIME = "custom_animation_time"
        const val KEY_VIBRATE_APP_HOVER = "vibrate_app_hover"
        const val KEY_VIBRATE_APP_LAUNCH = "vibrate_app_launch"
        const val KEY_HAPTIC_INTENSITY = "haptic_intensity"
        const val KEY_SHOW_NAME_APP_HOVER = "show_name_app_hover"
        const val KEY_SHOW_TOUCH_SELECTION = "show_touch_selection"
        const val KEY_SHOW_NEW_APP_TAG = "show_new_tag_app"
        const val KEY_SHOW_NOTIFICATION_BADGES = "show_notification_badges"
        const val KEY_SHOW_SEARCH_BAR = "show_search_bar"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_DEPTH_OF_FIELD = "depth_of_field_blur"
        const val KEY_LENS_VIGNETTE = "lens_vignette"
        const val KEY_FOCUS_PEAKING = "focus_peaking"
        const val KEY_CHROMATIC_ABERRATION = "chromatic_aberration"
        const val KEY_LENS_INERTIA = "lens_inertia"
        const val KEY_FOCUS_SNAP = "focus_snap"
        const val KEY_FOCUS_MAGNIFY = "focus_magnify"
        const val KEY_NEIGHBOUR_LABELS = "neighbour_labels"
        const val KEY_RECENT_DOTS = "recent_dots"
        const val KEY_LENS_ELASTIC_OVERSCROLL = "lens_elastic_overscroll"
        /** FISH-033: global (not per-lens) toggle for the idle lens centre drifting with device tilt. */
        const val KEY_TILT_PARALLAX = "tilt_parallax"
        // FISH-006: Smart Focus Lite toggle
        const val KEY_SMART_FOCUS_BIAS = "smart_focus_bias"
        /** FISH-027: per-lens warp profile, stored by enum name; never inherited. */
        const val KEY_LENS_PROFILE = "lens_profile"
        /** FISH-028: per-lens radius as a fraction of the legacy screen reach. */
        const val KEY_LENS_HOOD = "lens_hood"
        // Clean the Lens minimalist mode
        const val DEFAULT_CLEAN_LENS_MODE = false
        const val KEY_CLEAN_LENS_MODE = "clean_lens_mode"
        const val DEFAULT_SHOW_FOCUS_HALO = true
        const val KEY_SHOW_FOCUS_HALO = "show_focus_halo"
        const val KEY_ENABLE_T9_SEARCH_KEYPAD = "enable_t9_search_keypad"
        const val DEFAULT_ENABLE_T9_SEARCH_KEYPAD = false
        const val KEY_EDGE_SWIPE_LENS_SWITCH = "edge_swipe_lens_switch"
        val DEFAULT_EDGE_SWIPE_LENS_SWITCH = EdgeSwipeMode.BOTH
        // FEAT-009: SearchBar recent-apps-panel icon toggle (the lens-menu entry stays untoggleable)
        const val KEY_RECENT_APPS_QUICK_PANEL_ENABLED = "recent_apps_quick_panel_enabled"
        const val DEFAULT_RECENT_APPS_QUICK_PANEL_ENABLED = true
        // UI-012: per-quick-action toggles + custom search hint text.
        const val KEY_QUICK_ACTION_CALCULATOR = "quick_action_calculator_enabled"
        const val KEY_QUICK_ACTION_UNIT = "quick_action_unit_enabled"
        const val KEY_QUICK_ACTION_TIMER = "quick_action_timer_enabled"
        const val KEY_QUICK_ACTION_BATTERY = "quick_action_battery_enabled"
        const val KEY_QUICK_ACTION_SETTINGS = "quick_action_settings_enabled"
        const val KEY_SEARCH_HINT_TEXT = "search_hint_text"
        // SEARCH-004: flashlight toggle + wifi SSID quick actions, and permission-request memory
        // so each is only ever asked for once (see QuickActionEngine.resolveFlashlightToggle/
        // resolveWifiSsid for why "already asked" matters).
        const val KEY_QUICK_ACTION_FLASHLIGHT = "quick_action_flashlight_enabled"
        const val KEY_QUICK_ACTION_WIFI_SSID = "quick_action_wifi_ssid_enabled"
        // SEARCH-007: DND special access (ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) has no
        // system permission dialog to "remember a decline" for - it's always a manual Settings
        // hop the user explicitly taps into, so unlike KEY_FLASHLIGHT_PERMISSION_REQUESTED below,
        // this key only changes the row's copy (first ask vs. "still denied"), never hides it.
        const val KEY_QUICK_ACTION_DND = "quick_action_dnd_enabled"
        const val KEY_QUICK_ACTION_SCAN = "quick_action_scan_enabled"
        const val KEY_DND_PERMISSION_REQUESTED = "dnd_permission_requested"
        const val KEY_FLASHLIGHT_PERMISSION_REQUESTED = "flashlight_permission_requested"
        const val KEY_WIFI_SSID_PERMISSION_REQUESTED = "wifi_ssid_permission_requested"
        const val KEY_CONTACTS_PERMISSION_REQUESTED = "contacts_permission_requested"
        const val KEY_BACKGROUND = "background"
        const val KEY_BACKGROUND_COLOR = "background_color"
        const val KEY_HIGHLIGHT_COLOR = "show_touch_selection_color"
        const val KEY_ICON_PACK_LABEL_NAME = "icon_pack_label_name"
        const val KEY_SORT_TYPE = "sort_type"
        const val KEY_NIGHT_MODE = "night_mode"

        // PREF-001: stable, locale/reorder-independent keys. Store the enum's .name, not its
        // ordinal or a translated display string. Legacy KEY_SORT_TYPE/KEY_BACKGROUND values are
        // migrated on first read (see sortType/backgroundMode below) and never written again.
        const val KEY_SORT_TYPE_NAME = "sort_type_name"
        const val KEY_BACKGROUND_MODE = "background_mode"

        // FEAT-003: Accessible list-mode launcher preferences
        const val KEY_LAUNCHER_MODE = "launcher_mode"
        const val KEY_A11Y_SUGGESTION_DISMISSED = "a11y_list_mode_suggestion_dismissed"
        val DEFAULT_LAUNCHER_MODE = LauncherMode.FISHEYE

        const val KEY_READ_POLICY = "KEY_READ_POLICY${BuildConfig.VERSION_CODE}"

        // FISH-008 Phase 2: which LensWorkspace.id the home screen is currently showing.
        const val KEY_ACTIVE_LENS_ID = "active_lens_id"

        /** FISH-021: per-lens app scope, selection and frozen flag (suffixed `_<lensId>`, never inherited). */
        const val KEY_LENS_APP_SCOPE = "lens_app_scope"
        const val KEY_LENS_APP_SELECTION = "lens_app_selection"
        const val KEY_LENS_HIDDEN_APP_IDS = "lens_hidden_app_ids"
        const val KEY_LENS_FROZEN = "lens_frozen"
        const val KEY_COLLAPSED_LENS_GROUPS = "collapsed_lens_groups"
        const val KEY_SEARCH_FILTER_PRESET = "search_filter_preset"
    }

    fun save(name: String?, value: Int) {
        prefs.edit { putInt(name, value) }
    }

    fun save(name: String?, value: Float) {
        prefs.edit { putFloat(name, value) }
    }

    fun save(name: String?, value: Long) {
        prefs.edit { putLong(name, value) }
    }

    fun save(name: String?, value: String?) {
        prefs.edit { putString(name, value) }
    }

    // A damaged preferences file can hold a value of another type under any key; a plain prefs.getX then throws ClassCastException,
    // and most reads run in onCreate or onDraw. Each helper falls back to the call's own default, as if the key were missing.
    private fun readBoolean(name: String?, default: Boolean): Boolean = runCatching { prefs.getBoolean(name, default) }.getOrDefault(default)

    private fun readString(name: String?, default: String?): String? = runCatching { prefs.getString(name, default) }.getOrDefault(default)

    private fun readFloat(name: String?, default: Float): Float = runCatching { prefs.getFloat(name, default) }.getOrDefault(default)

    private fun readLong(name: String?, default: Long): Long = runCatching { prefs.getLong(name, default) }.getOrDefault(default)

    private fun readInt(name: String?, default: Int): Int = runCatching { prefs.getInt(name, default) }.getOrDefault(default)

    fun saveIconPackPackageName(packageName: String) {
        if (readString(KEY_ICON_PACK_PACKAGE_NAME, null) == packageName) return
        save(KEY_ICON_PACK_PACKAGE_NAME, packageName)
        (appContext as? com.mckimquyen.app.RApplication)?.iconPackManager?.invalidate()
    }

    /** UI-034: the stored icon-pack package name, "" (default pack) when none is stored. */
    fun storedIconPackPackageName(): String =
        readString(KEY_ICON_PACK_PACKAGE_NAME, DEFAULT_ICON_PACK_PACKAGE_NAME).orEmpty()

    fun saveLegacyIconPackLabel(label: String) {
        save(KEY_ICON_PACK_LABEL_NAME, label)
    }

    fun save(name: String?, value: Boolean) {
        prefs.edit { putBoolean(name, value) }
    }

    fun save(value: SortType) {
        save(KEY_SORT_TYPE_NAME, value.name)
    }

    fun save(value: BackgroundMode) {
        save(KEY_BACKGROUND_MODE, value.name)
    }

    @get:NightMode
    val nightMode: Int
        get() = when (runCatching { prefs.getInt(KEY_NIGHT_MODE, DEFAULT_NIGHT_MODE) }.getOrDefault(DEFAULT_NIGHT_MODE)) {
            AppCompatDelegate.MODE_NIGHT_NO -> AppCompatDelegate.MODE_NIGHT_NO
            AppCompatDelegate.MODE_NIGHT_YES -> AppCompatDelegate.MODE_NIGHT_YES
            // Deprecated by AppCompat, but still the "Auto" row the picker offers.
            @Suppress("DEPRECATION") AppCompatDelegate.MODE_NIGHT_AUTO_TIME -> AppCompatDelegate.MODE_NIGHT_AUTO_TIME
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }

    /** Auto-detected default for this device; see [calculateAutoDefaultIconSize]. */
    val autoDefaultIconSize: Float
        get() = calculateAutoDefaultIconSize(appContext.resources.configuration.smallestScreenWidthDp)

    /** Materializes the device-specific default while preserving an explicit user choice. */
    private fun initializeIconSizeDefault() {
        if (!prefs.contains(KEY_ICON_SIZE)) {
            prefs.edit { putFloat(KEY_ICON_SIZE, autoDefaultIconSize) }
        }
    }

    fun getFloat(name: String?): Float = when (name) {
        KEY_ICON_SIZE -> getFloatWithValidation(name, autoDefaultIconSize, MIN_ICON_SIZE, MAX_ICON_SIZE.toFloat() + MIN_ICON_SIZE)
        KEY_DISTORTION_FACTOR -> getFloatWithValidation(name, DEFAULT_DISTORTION_FACTOR, MIN_DISTORTION_FACTOR, MAX_DISTORTION_FACTOR / 2f + MIN_DISTORTION_FACTOR)
        KEY_SCALE_FACTOR -> getFloatWithValidation(name, DEFAULT_SCALE_FACTOR, MIN_SCALE_FACTOR, MAX_SCALE_FACTOR / 2f + MIN_SCALE_FACTOR)
        else -> readFloat(name, DEFAULT_FLOAT)
    }

    fun getLong(name: String): Long = when (name) {
        KEY_ANIMATION_TIME -> {
            val value = readLong(name, DEFAULT_ANIMATION_TIME)
            when {
                value < MIN_ANIMATION_TIME -> {
                    save(name, MIN_ANIMATION_TIME)
                    MIN_ANIMATION_TIME
                }
                value > MAX_ANIMATION_TIME / 2L + MIN_ANIMATION_TIME -> {
                    val maxValue = MAX_ANIMATION_TIME / 2L + MIN_ANIMATION_TIME
                    save(name, maxValue)
                    maxValue
                }
                else -> value
            }
        }
        else -> readLong(name, DEFAULT_LONG)
    }

    /** UI-026: highlight color as an Int; a missing or malformed pref yields the default highlight. */
    fun highlightColorInt(): Int =
        SafeColor.parse(readString(KEY_HIGHLIGHT_COLOR, DEFAULT_HIGHLIGHT_COLOR), DEFAULT_HIGHLIGHT_COLOR_INT)

    /** UI-026: background color as an Int; a missing or malformed pref yields the default background. */
    fun backgroundColorInt(): Int =
        SafeColor.parse(readString(KEY_BACKGROUND_COLOR, DEFAULT_BACKGROUND_COLOR), DEFAULT_BACKGROUND_COLOR_INT)

    /** Resolves stable icon-pack identity, migrating a uniquely matched legacy label once. */
    fun iconPackPackageName(iconPacks: List<UtilIconPackManager.IconPack>): String {
        val storedPackageName = readString(KEY_ICON_PACK_PACKAGE_NAME, null)
        if (storedPackageName != null) return storedPackageName

        val legacyLabel = readString(KEY_ICON_PACK_LABEL_NAME, DEFAULT_ICON_PACK_LABEL_NAME)
        if (legacyLabel == DEFAULT_ICON_PACK_LABEL_NAME) {
            saveIconPackPackageName(DEFAULT_ICON_PACK_PACKAGE_NAME)
            return DEFAULT_ICON_PACK_PACKAGE_NAME
        }

        val matchingPacks = iconPacks.filter { it.mName == legacyLabel }
        if (matchingPacks.size != 1) return DEFAULT_ICON_PACK_PACKAGE_NAME

        return matchingPacks.single().mPackageName.orEmpty().also { packageName ->
            if (packageName.isNotEmpty()) saveIconPackPackageName(packageName)
        }
    }

    fun getString(name: String?): String? = when (name) {
        KEY_BACKGROUND -> readString(name, DEFAULT_BACKGROUND)
        KEY_BACKGROUND_COLOR -> readString(name, DEFAULT_BACKGROUND_COLOR)
        KEY_HIGHLIGHT_COLOR -> readString(name, DEFAULT_HIGHLIGHT_COLOR)
        KEY_ICON_PACK_LABEL_NAME -> readString(name, DEFAULT_ICON_PACK_LABEL_NAME)
        KEY_ACTIVE_LENS_ID -> readString(name, LensWorkspace.DEFAULT_LENS_ID)
        else -> readString(name, DEFAULT_STRING)
    }

    fun getBoolean(name: String?): Boolean = when (name) {
        KEY_VIBRATE_APP_HOVER -> readBoolean(name, DEFAULT_VIBRATE_APP_HOVER)
        KEY_VIBRATE_APP_LAUNCH -> readBoolean(name, DEFAULT_VIBRATE_APP_LAUNCH)
        KEY_SHOW_NAME_APP_HOVER -> readBoolean(name, DEFAULT_SHOW_NAME_APP_HOVER)
        KEY_SHOW_TOUCH_SELECTION -> readBoolean(name, DEFAULT_SHOW_TOUCH_SELECTION)
        KEY_SHOW_NEW_APP_TAG -> readBoolean(name, DEFAULT_SHOW_NEW_APP_TAG)
        KEY_SHOW_NOTIFICATION_BADGES -> readBoolean(name, DEFAULT_SHOW_NOTIFICATION_BADGES)
        KEY_SHOW_SEARCH_BAR -> readBoolean(name, DEFAULT_SHOW_SEARCH_BAR)
        KEY_KEEP_SCREEN_ON -> readBoolean(name, DEFAULT_KEEP_SCREEN_ON)
        KEY_DEPTH_OF_FIELD -> readBoolean(name, DEFAULT_DEPTH_OF_FIELD)
        KEY_LENS_VIGNETTE -> readBoolean(name, DEFAULT_LENS_VIGNETTE)
        KEY_FOCUS_PEAKING -> readBoolean(name, DEFAULT_FOCUS_PEAKING)
        KEY_CHROMATIC_ABERRATION -> readBoolean(name, DEFAULT_CHROMATIC_ABERRATION)
        KEY_LENS_INERTIA -> readBoolean(name, DEFAULT_LENS_INERTIA)
        KEY_FOCUS_SNAP -> readBoolean(name, DEFAULT_FOCUS_SNAP)
        KEY_FOCUS_MAGNIFY -> readBoolean(name, DEFAULT_FOCUS_MAGNIFY)
        KEY_NEIGHBOUR_LABELS -> readBoolean(name, DEFAULT_NEIGHBOUR_LABELS)
        KEY_RECENT_DOTS -> readBoolean(name, DEFAULT_RECENT_DOTS)
        KEY_LENS_ELASTIC_OVERSCROLL -> readBoolean(name, DEFAULT_LENS_ELASTIC_OVERSCROLL)
        KEY_TILT_PARALLAX -> readBoolean(name, DEFAULT_TILT_PARALLAX)
        KEY_SMART_FOCUS_BIAS -> readBoolean(name, DEFAULT_SMART_FOCUS_BIAS)
        KEY_CLEAN_LENS_MODE -> readBoolean(name, DEFAULT_CLEAN_LENS_MODE)
        KEY_SHOW_FOCUS_HALO -> readBoolean(name, DEFAULT_SHOW_FOCUS_HALO)
        KEY_ENABLE_T9_SEARCH_KEYPAD -> readBoolean(name, DEFAULT_ENABLE_T9_SEARCH_KEYPAD)
        KEY_RECENT_APPS_QUICK_PANEL_ENABLED -> readBoolean(name, DEFAULT_RECENT_APPS_QUICK_PANEL_ENABLED)
        KEY_QUICK_ACTION_CALCULATOR, KEY_QUICK_ACTION_UNIT, KEY_QUICK_ACTION_TIMER,
        KEY_QUICK_ACTION_BATTERY, KEY_QUICK_ACTION_SETTINGS,
        KEY_QUICK_ACTION_FLASHLIGHT, KEY_QUICK_ACTION_WIFI_SSID, KEY_QUICK_ACTION_DND,
        KEY_QUICK_ACTION_SCAN ->
            readBoolean(name, DEFAULT_QUICK_ACTION_ENABLED)
        // KEY_FLASHLIGHT_PERMISSION_REQUESTED / KEY_WIFI_SSID_PERMISSION_REQUESTED fall through
        // to the else branch below - default false is exactly DEFAULT_BOOLEAN already.
        else -> readBoolean(name, DEFAULT_BOOLEAN)
    }

    fun getHapticIntensity(): HapticIntensity =
        HapticIntensity.from(
            runCatching { prefs.getInt(KEY_HAPTIC_INTENSITY, DEFAULT_HAPTIC_INTENSITY) }
                .getOrDefault(DEFAULT_HAPTIC_INTENSITY)
        )

    fun saveHapticIntensity(value: HapticIntensity) {
        save(KEY_HAPTIC_INTENSITY, value.ordinal)
    }

    val sortType: SortType
        get() {
            val storedName = readString(KEY_SORT_TYPE_NAME, null)
            if (storedName != null) {
                return runCatching { SortType.valueOf(storedName) }.getOrDefault(DEFAULT_SORT_TYPE_ENUM)
            }
            // Legacy migration: old installs stored SortType.ordinal as a raw Int, which breaks
            // (wrong value, or ArrayIndexOutOfBounds) if the enum is ever reordered/resized.
            val legacyOrdinal = readInt(KEY_SORT_TYPE, DEFAULT_SORT_TYPE)
            val migrated = SortType.entries.getOrNull(legacyOrdinal) ?: DEFAULT_SORT_TYPE_ENUM
            save(migrated)
            return migrated
        }

    val backgroundMode: BackgroundMode
        get() {
            val storedName = readString(KEY_BACKGROUND_MODE, null)
            if (storedName != null) {
                return runCatching { BackgroundMode.valueOf(storedName) }.getOrDefault(DEFAULT_BACKGROUND_MODE)
            }
            // Legacy migration: old installs stored the dialog's displayed English item text
            // ("Wallpaper"/"Color") as the domain value itself - fragile the moment that text is
            // ever localized. Unknown/corrupt legacy values fall back to the default, never crash.
            val legacy = readString(KEY_BACKGROUND, null)
            val migrated = when (legacy) {
                "Color" -> BackgroundMode.COLOR
                "Wallpaper" -> BackgroundMode.WALLPAPER
                else -> DEFAULT_BACKGROUND_MODE
            }
            save(migrated)
            return migrated
        }

    fun getLauncherMode(): LauncherMode {
        val storedName = readString(KEY_LAUNCHER_MODE, null)
        return LauncherMode.fromPrefValue(storedName)
    }

    fun getEdgeSwipeMode(): EdgeSwipeMode {
        val stored = runCatching { prefs.getString(KEY_EDGE_SWIPE_LENS_SWITCH, null) }.getOrNull()
        return EdgeSwipeMode.fromStored(stored)
    }

    fun saveEdgeSwipeMode(mode: EdgeSwipeMode) {
        save(KEY_EDGE_SWIPE_LENS_SWITCH, mode.name)
    }

    fun getEnableT9SearchKeypad(): Boolean =
        getBoolean(KEY_ENABLE_T9_SEARCH_KEYPAD)

    fun saveEnableT9SearchKeypad(value: Boolean) {
        save(KEY_ENABLE_T9_SEARCH_KEYPAD, value)
    }

    fun getLensElasticOverscroll(): Boolean =
        getBoolean(KEY_LENS_ELASTIC_OVERSCROLL)

    fun saveLensElasticOverscroll(value: Boolean) {
        save(KEY_LENS_ELASTIC_OVERSCROLL, value)
    }

    fun getTiltParallax(): Boolean =
        getBoolean(KEY_TILT_PARALLAX)

    fun saveTiltParallax(value: Boolean) {
        save(KEY_TILT_PARALLAX, value)
    }

    fun setLauncherMode(mode: LauncherMode) {
        save(KEY_LAUNCHER_MODE, mode.prefValue)
    }

    fun isListMode(): Boolean = getLauncherMode() == LauncherMode.LIST

    fun isA11ySuggestionDismissed(): Boolean = readBoolean(KEY_A11Y_SUGGESTION_DISMISSED, false)

    fun dismissA11ySuggestion() {
        save(KEY_A11Y_SUGGESTION_DISMISSED, true)
    }

    fun shouldSuggestAccessibleListMode(): Boolean {
        if (isListMode() || isA11ySuggestionDismissed()) return false
        val am = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager ?: return false
        if (!am.isEnabled) return false
        val spokenServices = am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
        return !spokenServices.isNullOrEmpty() || am.isTouchExplorationEnabled
    }

    // ========================================================================
    // FISH-008 Phase 3: Per-lens physics & Smart Focus configuration
    //
    // A lens stores its overrides under "<key>_<lensId>". The default lens has
    // no suffix at all, so it reads and writes the very keys every pre-Phase-3
    // install already has - a single-lens setup is byte-for-byte unchanged. A
    // lens that has never been given its own value inherits the shared one, so
    // adding a lens never silently resets its physics to the hardcoded default.
    // ========================================================================

    fun lensKey(baseKey: String, lensId: String?): String =
        if (lensId.isNullOrEmpty() || lensId == LensWorkspace.DEFAULT_LENS_ID) {
            baseKey
        } else {
            "${baseKey}_$lensId"
        }

    fun getDistortionFactor(lensId: String?): Float {
        val key = lensKey(KEY_DISTORTION_FACTOR, lensId)
        return if (prefs.contains(key)) {
            getFloatWithValidation(
                key,
                DEFAULT_DISTORTION_FACTOR,
                MIN_DISTORTION_FACTOR,
                MAX_DISTORTION_FACTOR / 2f + MIN_DISTORTION_FACTOR
            )
        } else {
            getFloat(KEY_DISTORTION_FACTOR)
        }
    }

    fun saveDistortionFactor(lensId: String?, value: Float) {
        save(lensKey(KEY_DISTORTION_FACTOR, lensId), value)
    }

    /**
     * FISH-018: per-lens icon size, same shape as [getDistortionFactor]. The default lens maps to
     * the legacy unsuffixed key (via [lensKey]); a lens with no override of its own inherits the
     * shared, already-validated value.
     */
    fun getIconSize(lensId: String?): Float {
        val key = lensKey(KEY_ICON_SIZE, lensId)
        // The shared key is also read through runCatching: a lens that inherits it must not crash
        // onDraw because of one wrong-typed value.
        val effectiveKey = if (prefs.contains(key)) key else KEY_ICON_SIZE
        return runCatching {
            getFloatWithValidation(
                effectiveKey,
                autoDefaultIconSize,
                MIN_ICON_SIZE,
                MAX_ICON_SIZE.toFloat() + MIN_ICON_SIZE
            )
        }.getOrDefault(autoDefaultIconSize).takeIf { it.isFinite() } ?: autoDefaultIconSize
    }

    fun saveIconSize(lensId: String?, value: Float) {
        save(lensKey(KEY_ICON_SIZE, lensId), value)
    }

    // FISH-021: unlike distortion/icon size these never fall back to the shared key - the default
    // lens owns the unsuffixed key, so a fallback would copy its selection into every new lens.
    // Each read goes through runCatching so one wrong-typed value can never crash a draw or bind.
    fun getLensAppScope(lensId: String?): LensAppScope =
        runCatching { prefs.getString(lensKey(KEY_LENS_APP_SCOPE, lensId), null) }
            .getOrNull()
            .let(LensAppScope::fromStored)

    fun saveLensAppScope(lensId: String?, scope: LensAppScope) {
        save(lensKey(KEY_LENS_APP_SCOPE, lensId), scope.name)
    }

    fun getLensAppSelection(lensId: String?): Set<String> =
        runCatching { prefs.getStringSet(lensKey(KEY_LENS_APP_SELECTION, lensId), null)?.toSet() }
            .getOrNull() ?: emptySet()

    fun saveLensAppSelection(lensId: String?, ids: Set<String>) {
        // Copy: SharedPreferences must never be handed a set the caller can still mutate.
        prefs.edit { putStringSet(lensKey(KEY_LENS_APP_SELECTION, lensId), HashSet(ids)) }
    }

    fun getLensHiddenAppIds(lensId: String?): Set<String> =
        runCatching { prefs.getStringSet(lensKey(KEY_LENS_HIDDEN_APP_IDS, lensId), null)?.toSet() }
            .getOrNull().orEmpty()

    fun saveLensHiddenAppIds(lensId: String?, ids: Set<String>) {
        require(ids.all(String::isNotBlank)) { "Hidden app identifiers must not be blank" }
        prefs.edit { putStringSet(lensKey(KEY_LENS_HIDDEN_APP_IDS, lensId), HashSet(ids)) }
    }

    fun isLensFrozen(lensId: String?): Boolean =
        runCatching { prefs.getBoolean(lensKey(KEY_LENS_FROZEN, lensId), false) }.getOrDefault(false)

    fun saveLensFrozen(lensId: String?, frozen: Boolean) {
        save(lensKey(KEY_LENS_FROZEN, lensId), frozen)
    }

    fun snapshotWorkspacePreferences(): WorkspacePreferencesSnapshot {
        val appState = prefs.all.filterKeys { isWorkspacePreferenceKey(it) || isLensPhysicsKey(it) }.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
        return WorkspacePreferencesSnapshot(
            appState,
            readString(KEY_ACTIVE_LENS_ID, null),
            getCollapsedLensGroups()
        )
    }

    fun getCollapsedLensGroups(): Set<String> =
        runCatching { prefs.getStringSet(KEY_COLLAPSED_LENS_GROUPS, null)?.toSet() }.getOrNull().orEmpty()

    fun saveCollapsedLensGroups(groupNames: Set<String>) {
        prefs.edit { putStringSet(KEY_COLLAPSED_LENS_GROUPS, HashSet(groupNames)) }
    }

    fun replaceWorkspacePreferences(
        lensSettings: List<LensAppSettingsBackup>,
        activeLensId: String,
        collapsedGroupNames: Set<String> = emptySet()
    ): Boolean {
        val lensIds = lensSettings.map { it.lensId }
        require(lensIds.toSet().size == lensIds.size) { "Duplicate lens settings IDs" }
        require(LensWorkspace.DEFAULT_LENS_ID in lensIds) { "Default lens settings are required" }
        // ponytail: explicit commit() on purpose - backup import/rollback needs the synchronous
        // result, which KTX prefs.edit { } (apply()) cannot return. Do not "fix" UseKtx here.
        @Suppress("UseKtx")
        val editor = prefs.edit()
        prefs.all.keys.filter(::isWorkspacePreferenceKey).forEach(editor::remove)
        lensSettings.forEach { lens ->
            editor.putString(lensKey(KEY_LENS_APP_SCOPE, lens.lensId), lens.scope.name)
            editor.putStringSet(lensKey(KEY_LENS_APP_SELECTION, lens.lensId), HashSet(lens.selectedAppIds))
            editor.putStringSet(lensKey(KEY_LENS_HIDDEN_APP_IDS, lens.lensId), HashSet(lens.temporarilyHiddenAppIds))
            editor.putBoolean(lensKey(KEY_LENS_FROZEN, lens.lensId), lens.frozen)
            lens.physics?.let { applyPhysicsBackup(editor, lens.lensId, it) }
        }
        editor.putString(KEY_ACTIVE_LENS_ID, activeLensId.takeIf(lensIds::contains) ?: LensWorkspace.DEFAULT_LENS_ID)
        editor.putStringSet(KEY_COLLAPSED_LENS_GROUPS, HashSet(collapsedGroupNames))
        return editor.commit()
    }

    fun replaceWorkspacePreferencesForSchema(
        schemaVersion: Int,
        lensSettings: List<LensAppSettingsBackup>,
        activeLensId: String
    ): Boolean = if (schemaVersion == 1) true else replaceWorkspacePreferences(lensSettings, activeLensId)

    fun reconcileActiveLens(validLensIds: Set<String>): Boolean {
        val activeLensId = readString(KEY_ACTIVE_LENS_ID, LensWorkspace.DEFAULT_LENS_ID)
        if (activeLensId in validLensIds) return true
        @Suppress("UseKtx") // commit() result is the contract; KTX apply() returns nothing
        return prefs.edit().putString(KEY_ACTIVE_LENS_ID, LensWorkspace.DEFAULT_LENS_ID).commit()
    }

    /** UI-034: raw values of exactly [keys]; a key that is not stored maps to null so undo can remove it again. */
    fun snapshotKeys(keys: Set<String>): ResetSnapshot {
        val all = prefs.all
        return ResetSnapshot(keys.associateWith { all[it] })
    }

    /** UI-034: puts back only the keys in [snapshot]; null removes the key. Synchronous so the caller knows it stuck. */
    fun restoreKeys(snapshot: ResetSnapshot): Boolean {
        @Suppress("UseKtx") // undo must report whether the synchronous commit succeeded
        val editor = prefs.edit()
        snapshot.values.forEach { (key, value) ->
            when (value) {
                null -> editor.remove(key)
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        return editor.commit()
    }

    fun restoreWorkspacePreferences(snapshot: WorkspacePreferencesSnapshot): Boolean {
        @Suppress("UseKtx") // rollback must report whether the synchronous commit succeeded
        val editor = prefs.edit()
        prefs.all.keys.filter { isWorkspacePreferenceKey(it) || isLensPhysicsKey(it) }.forEach(editor::remove)
        snapshot.values.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        if (snapshot.activeLensId == null) editor.remove(KEY_ACTIVE_LENS_ID)
        else editor.putString(KEY_ACTIVE_LENS_ID, snapshot.activeLensId)
        editor.putStringSet(KEY_COLLAPSED_LENS_GROUPS, HashSet(snapshot.collapsedGroupNames))
        return editor.commit()
    }

    /** DB-007: raw per-lens physics, only keys that exist (never the clamped/inherited getter value). */
    fun getLensPhysicsBackup(lensId: String): LensPhysicsBackup {
        fun rawFloat(baseKey: String): Float? =
            lensKey(baseKey, lensId).takeIf(prefs::contains)?.let { runCatching { prefs.getFloat(it, 0f) }.getOrNull() }
        return LensPhysicsBackup(
            distortionFactor = rawFloat(KEY_DISTORTION_FACTOR),
            iconSize = rawFloat(KEY_ICON_SIZE),
            customDistortionFactor = rawFloat(KEY_CUSTOM_DISTORTION_FACTOR),
            smartFocusBias = lensKey(KEY_SMART_FOCUS_BIAS, lensId).takeIf(prefs::contains)
                ?.let { runCatching { prefs.getBoolean(it, false) }.getOrNull() },
            lensProfile = lensKey(KEY_LENS_PROFILE, lensId).takeIf(prefs::contains)
                ?.let { runCatching { prefs.getString(it, null) }.getOrNull() },
            lensHood = lensKey(KEY_LENS_HOOD, lensId).takeIf(prefs::contains)
                ?.let { runCatching { prefs.getFloat(it, LensHood.FULL) }.getOrNull() }
        )
    }

    /**
     * Missing field on a secondary lens removes its override (inherits the shared key again); on the
     * default lens the key IS the shared value every inheriting lens reads, so it is left alone.
     */
    private fun applyPhysicsBackup(editor: SharedPreferences.Editor, lensId: String, physics: LensPhysicsBackup) {
        val isDefault = lensId == LensWorkspace.DEFAULT_LENS_ID
        fun float(baseKey: String, value: Float?) {
            val key = lensKey(baseKey, lensId)
            if (value != null) editor.putFloat(key, value) else if (!isDefault) editor.remove(key)
        }
        float(KEY_DISTORTION_FACTOR, physics.distortionFactor)
        float(KEY_ICON_SIZE, physics.iconSize)
        float(KEY_CUSTOM_DISTORTION_FACTOR, physics.customDistortionFactor)
        val biasKey = lensKey(KEY_SMART_FOCUS_BIAS, lensId)
        if (physics.smartFocusBias != null) editor.putBoolean(biasKey, physics.smartFocusBias)
        else if (!isDefault) editor.remove(biasKey)
        val profileKey = lensKey(KEY_LENS_PROFILE, lensId)
        if (physics.lensProfile != null) editor.putString(profileKey, physics.lensProfile)
        else if (!isDefault) editor.remove(profileKey)
        val hoodKey = lensKey(KEY_LENS_HOOD, lensId)
        if (physics.lensHood != null) editor.putFloat(hoodKey, LensHood.clamp(physics.lensHood))
        else if (!isDefault) editor.remove(hoodKey)
    }

    // Deliberately separate from isWorkspacePreferenceKey: a legacy import must not wipe physics.
    private fun isLensPhysicsKey(key: String): Boolean =
        listOf(KEY_DISTORTION_FACTOR, KEY_ICON_SIZE, KEY_CUSTOM_DISTORTION_FACTOR, KEY_SMART_FOCUS_BIAS, KEY_LENS_PROFILE, KEY_LENS_HOOD)
            .any { key == it || key.startsWith("${it}_") }

    private fun isWorkspacePreferenceKey(key: String): Boolean =
        key == KEY_LENS_APP_SCOPE || key.startsWith("${KEY_LENS_APP_SCOPE}_") ||
            key == KEY_LENS_APP_SELECTION || key.startsWith("${KEY_LENS_APP_SELECTION}_") ||
            key == KEY_LENS_HIDDEN_APP_IDS || key.startsWith("${KEY_LENS_HIDDEN_APP_IDS}_") ||
            key == KEY_LENS_FROZEN || key.startsWith("${KEY_LENS_FROZEN}_") ||
            key == KEY_COLLAPSED_LENS_GROUPS

    /** FISH-012: null means no pinch was left unresolved for this lens. */
    fun getPendingDistortionFactor(lensId: String?): Float? {
        val key = lensKey(KEY_PENDING_DISTORTION_FACTOR, lensId)
        return if (prefs.contains(key)) runCatching { prefs.getFloat(key, 0f) }.getOrNull() else null
    }

    fun savePendingDistortionFactor(lensId: String?, value: Float) {
        save(lensKey(KEY_PENDING_DISTORTION_FACTOR, lensId), value)
    }

    fun clearPendingDistortionFactor(lensId: String?) {
        prefs.edit { remove(lensKey(KEY_PENDING_DISTORTION_FACTOR, lensId)) }
    }

    /** FISH-013: survives a process kill between the Share-lens tap and export finishing.
     *  Writes go through `prefs.edit { }` (apply(), async) - same as FISH-012's pending-distortion
     *  key - which Android flushes on a normal app-stop/process-death sequence, but not against a
     *  raw SIGKILL landing in the narrow pre-flush window. Accepted precedent, not a regression. */
    fun hasPendingAutoExportLens(): Boolean {
        if (!readBoolean(KEY_PENDING_AUTO_EXPORT_LENS, false)) return false
        val madeAt = runCatching { prefs.getLong(KEY_PENDING_AUTO_EXPORT_LENS_AT, 0L) }.getOrDefault(0L)
        val age = System.currentTimeMillis() - madeAt
        // A request left behind by a killed run must not open the share sheet days later; a flag with no time (older build) cannot be trusted either.
        if (madeAt <= 0L || age < 0L || age > PENDING_AUTO_EXPORT_MAX_AGE_MS) {
            clearPendingAutoExportLens()
            return false
        }
        return true
    }

    fun setPendingAutoExportLens(value: Boolean) {
        if (!value) {
            clearPendingAutoExportLens()
            return
        }
        prefs.edit {
            putBoolean(KEY_PENDING_AUTO_EXPORT_LENS, true)
            putLong(KEY_PENDING_AUTO_EXPORT_LENS_AT, System.currentTimeMillis())
        }
    }

    fun clearPendingAutoExportLens() {
        prefs.edit {
            remove(KEY_PENDING_AUTO_EXPORT_LENS)
            remove(KEY_PENDING_AUTO_EXPORT_LENS_AT)
        }
    }

    /** SEARCH-009: persistent search filter preset for SearchView filter chips. */
    fun getSearchFilterPreset(): com.mckimquyen.model.SearchFilterPreset =
        runCatching { prefs.getString(KEY_SEARCH_FILTER_PRESET, null) }
            .getOrNull()
            .let(com.mckimquyen.model.SearchFilterPreset::fromStored)

    fun saveSearchFilterPreset(preset: com.mckimquyen.model.SearchFilterPreset) {
        save(KEY_SEARCH_FILTER_PRESET, preset.name)
    }

    fun isSmartFocusBias(lensId: String?): Boolean {
        val key = lensKey(KEY_SMART_FOCUS_BIAS, lensId)
        return if (prefs.contains(key)) {
            readBoolean(key, DEFAULT_SMART_FOCUS_BIAS)
        } else {
            getBoolean(KEY_SMART_FOCUS_BIAS)
        }
    }

    fun saveSmartFocusBias(lensId: String?, value: Boolean) {
        save(lensKey(KEY_SMART_FOCUS_BIAS, lensId), value)
    }

    // FISH-027: unlike distortion/icon size this never falls back to the shared key - the default lens
    // owns the unsuffixed key, so a fallback would copy its profile into every new lens.
    fun getLensProfile(lensId: String?): LensProfile =
        runCatching { prefs.getString(lensKey(KEY_LENS_PROFILE, lensId), null) }
            .getOrNull()
            .let(LensProfile::fromStored)

    fun saveLensProfile(lensId: String?, profile: LensProfile) {
        save(lensKey(KEY_LENS_PROFILE, lensId), profile.name)
    }

    /** FISH-028: hood never inherits another lens; missing or malformed values mean FULL. */
    fun getLensHood(lensId: String?): Float {
        val key = lensKey(KEY_LENS_HOOD, lensId)
        if (!prefs.contains(key)) return LensHood.FULL
        return runCatching { LensHood.clamp(prefs.getFloat(key, LensHood.FULL)) }.getOrDefault(LensHood.FULL)
    }

    fun saveLensHood(lensId: String?, value: Float) {
        save(lensKey(KEY_LENS_HOOD, lensId), LensHood.clamp(value))
    }

    /** Materializes copied lens settings onto [toLensId]; distortion starts from copied app count. */
    fun duplicateLensSettings(fromLensId: String, toLensId: String, copiedAppCount: Int) {
        val smartFocus = isSmartFocusBias(fromLensId)
        saveDistortionFactor(toLensId, ApertureAutoDefault.forAppCount(copiedAppCount))
        saveSmartFocusBias(toLensId, smartFocus)
        saveLensProfile(toLensId, getLensProfile(fromLensId))
        lensKey(KEY_LENS_HOOD, fromLensId).takeIf(prefs::contains)?.let {
            saveLensHood(toLensId, runCatching { prefs.getFloat(it, LensHood.FULL) }.getOrDefault(LensHood.FULL))
        }
        saveIconSize(toLensId, getIconSize(fromLensId))
        saveLensAppScope(toLensId, getLensAppScope(fromLensId))
        saveLensAppSelection(toLensId, getLensAppSelection(fromLensId))
        saveLensHiddenAppIds(toLensId, getLensHiddenAppIds(fromLensId))
        saveLensFrozen(toLensId, isLensFrozen(fromLensId))
        // FISH-015: only carry the Custom distortion forward once a real Custom preset already
        // exists somewhere - otherwise getCustomDistortionFactor() is merely falling back to the
        // live distortion above, which is not a saved preset. Materializing that fallback as a
        // real per-lens override here would go stale: it would silently win over the correct
        // base-custom fallback the moment the user saves a genuine Custom preset later.
        if (hasCustomPreset()) {
            saveCustomDistortionFactor(toLensId, getCustomDistortionFactor(fromLensId))
        }
    }

    /**
     * FISH-036: giá trị hiệu lực của [lensId] để xuất, đọc thẳng từ prefs mà không gọi getter có
     * clamp-và-ghi. Null nếu có giá trị sai kiểu, không hữu hạn hoặc ngoài range đang hỗ trợ.
     */
    fun captureOpticalProfile(lensId: String): LensOpticalProfile? {
        if (lensId.isBlank()) return null
        val all = prefs.all
        fun floatOf(key: String, default: Float): Float? = when (val raw = all[key]) {
            null -> default
            is Float -> raw.takeIf { it.isFinite() }
            else -> null
        }
        fun inheritedKey(base: String): String = lensKey(base, lensId).takeIf(all::containsKey) ?: base
        val distortion = floatOf(inheritedKey(KEY_DISTORTION_FACTOR), DEFAULT_DISTORTION_FACTOR) ?: return null
        val icon = floatOf(inheritedKey(KEY_ICON_SIZE), autoDefaultIconSize) ?: return null
        val scale = floatOf(KEY_SCALE_FACTOR, DEFAULT_SCALE_FACTOR) ?: return null
        val hood = floatOf(lensKey(KEY_LENS_HOOD, lensId), LensHood.FULL) ?: return null
        val animation = when (val raw = all[KEY_ANIMATION_TIME]) {
            null -> DEFAULT_ANIMATION_TIME
            is Long -> raw
            else -> return null
        }
        val smartFocus = when (val raw = all[inheritedKey(KEY_SMART_FOCUS_BIAS)]) {
            null -> DEFAULT_SMART_FOCUS_BIAS
            is Boolean -> raw
            else -> return null
        }
        val profile = when (val raw = all[lensKey(KEY_LENS_PROFILE, lensId)]) {
            null -> LensProfile.FISHEYE
            is String -> LensProfile.fromStored(raw)
            else -> return null
        }
        val custom = if (all.containsKey(KEY_CUSTOM_SCALE_FACTOR)) {
            val customDistortion = floatOf(
                lensKey(KEY_CUSTOM_DISTORTION_FACTOR, lensId).takeIf(all::containsKey) ?: KEY_CUSTOM_DISTORTION_FACTOR.takeIf(all::containsKey)
                    ?: inheritedKey(KEY_DISTORTION_FACTOR),
                distortion
            ) ?: return null
            val customScale = floatOf(KEY_CUSTOM_SCALE_FACTOR, DEFAULT_SCALE_FACTOR) ?: return null
            val customTime = when (val raw = all[KEY_CUSTOM_ANIMATION_TIME]) {
                null -> DEFAULT_ANIMATION_TIME
                is Long -> raw
                else -> return null
            }
            OpticalCustomPreset(customDistortion, customScale, customTime)
        } else null
        return LensOpticalProfile(profile, distortion, scale, icon, animation, hood, smartFocus, custom)
            .takeIf(LensOpticalProfile::isValid)
    }

    /** FISH-036: đúng tập key một lần import chạm vào; Custom chỉ có khi file mang Custom. */
    fun opticalProfileKeys(lensId: String, includesCustom: Boolean): Set<String> = buildSet {
        add(lensKey(KEY_DISTORTION_FACTOR, lensId))
        add(lensKey(KEY_ICON_SIZE, lensId))
        add(lensKey(KEY_SMART_FOCUS_BIAS, lensId))
        add(lensKey(KEY_LENS_PROFILE, lensId))
        add(lensKey(KEY_LENS_HOOD, lensId))
        add(lensKey(KEY_PENDING_DISTORTION_FACTOR, lensId))
        add(KEY_SCALE_FACTOR)
        add(KEY_ANIMATION_TIME)
        if (includesCustom) {
            add(lensKey(KEY_CUSTOM_DISTORTION_FACTOR, lensId))
            add(KEY_CUSTOM_SCALE_FACTOR)
            add(KEY_CUSTOM_ANIMATION_TIME)
        }
    }

    /**
     * FISH-036: ghi cả bộ quang học bằng một commit đồng bộ. Commit lỗi thì khôi phục đúng các key
     * đã chạm. Gọi trên IO; Room không nằm trong transaction này nên caller tự kiểm lens đích.
     */
    @Suppress("UseKtx") // Cần kết quả đồng bộ của commit() để quyết định rollback.
    fun applyOpticalProfile(lensId: String, profile: LensOpticalProfile): OpticalProfileApplyResult {
        if (lensId.isBlank() || !profile.isValid()) return OpticalProfileApplyResult.FAILED_RESTORED
        val snapshot = snapshotKeys(opticalProfileKeys(lensId, profile.custom != null))
        val committed = try {
            val editor = prefs.edit()
            editor.putString(lensKey(KEY_LENS_PROFILE, lensId), profile.profile.name)
            editor.putFloat(lensKey(KEY_DISTORTION_FACTOR, lensId), profile.distortionFactor)
            editor.putFloat(lensKey(KEY_ICON_SIZE, lensId), profile.iconSize)
            editor.putBoolean(lensKey(KEY_SMART_FOCUS_BIAS, lensId), profile.smartFocusBias)
            editor.putFloat(lensKey(KEY_LENS_HOOD, lensId), profile.hood)
            editor.putFloat(KEY_SCALE_FACTOR, profile.scaleFactor)
            editor.putLong(KEY_ANIMATION_TIME, profile.animationTimeMs)
            editor.remove(lensKey(KEY_PENDING_DISTORTION_FACTOR, lensId))
            profile.custom?.let { saved ->
                editor.putFloat(lensKey(KEY_CUSTOM_DISTORTION_FACTOR, lensId), saved.distortionFactor)
                editor.putFloat(KEY_CUSTOM_SCALE_FACTOR, saved.scaleFactor)
                editor.putLong(KEY_CUSTOM_ANIMATION_TIME, saved.animationTimeMs)
            }
            editor.commit()
        } catch (error: RuntimeException) {
            Logger.e("UtilSettings: optical profile commit failed", error)
            false
        }
        if (committed) return OpticalProfileApplyResult.APPLIED
        val restored = try {
            restoreKeys(snapshot)
        } catch (error: RuntimeException) {
            Logger.e("UtilSettings: optical profile restore failed", error)
            false
        }
        return if (restored) OpticalProfileApplyResult.FAILED_RESTORED else OpticalProfileApplyResult.RESTORE_FAILED
    }

    fun deleteLensSettings(lensId: String) {
        if (lensId.isNotEmpty()) LensLockStore(appContext).delete(lensId)
        if (lensId.isNotEmpty()) prefs.edit { remove(lensKey(KEY_LENS_HIDDEN_APP_IDS, lensId)) }
        if (lensId.isNotEmpty() && lensId != LensWorkspace.DEFAULT_LENS_ID) {
            prefs.edit {
                remove("${KEY_DISTORTION_FACTOR}_$lensId")
                remove("${KEY_SMART_FOCUS_BIAS}_$lensId")
                remove("${KEY_LENS_PROFILE}_$lensId")
                remove("${KEY_LENS_HOOD}_$lensId")
                remove("${KEY_ICON_SIZE}_$lensId")
                remove("${KEY_LENS_APP_SCOPE}_$lensId")
                remove("${KEY_LENS_APP_SELECTION}_$lensId")
                remove("${KEY_LENS_FROZEN}_$lensId")
                remove("${KEY_PENDING_DISTORTION_FACTOR}_$lensId")
                remove("${KEY_CUSTOM_DISTORTION_FACTOR}_$lensId")
            }
        }
    }

    // ========================================================================
    // FISH-015: the single user-saved "Custom" lens physics preset. Distortion is per-lens
    // (same lensKey() split as KEY_DISTORTION_FACTOR); scale/animation-time are global (same
    // scope as KEY_SCALE_FACTOR/KEY_ANIMATION_TIME). Saving always writes all three together, so
    // hasCustomPreset() checking one global key is a reliable "ever saved" signal.
    // ========================================================================

    fun getCustomDistortionFactor(lensId: String?): Float {
        val key = lensKey(KEY_CUSTOM_DISTORTION_FACTOR, lensId)
        return if (prefs.contains(key)) {
            getFloatWithValidation(
                key,
                DEFAULT_DISTORTION_FACTOR,
                MIN_DISTORTION_FACTOR,
                MAX_DISTORTION_FACTOR / 2f + MIN_DISTORTION_FACTOR
            )
        } else if (prefs.contains(KEY_CUSTOM_DISTORTION_FACTOR)) {
            getFloatWithValidation(
                KEY_CUSTOM_DISTORTION_FACTOR,
                DEFAULT_DISTORTION_FACTOR,
                MIN_DISTORTION_FACTOR,
                MAX_DISTORTION_FACTOR / 2f + MIN_DISTORTION_FACTOR
            )
        } else {
            // No custom value has ever been saved for this lens or as a base default - show
            // this lens's own live effective distortion rather than inventing one.
            getDistortionFactor(lensId)
        }
    }

    fun saveCustomDistortionFactor(lensId: String?, value: Float) {
        save(lensKey(KEY_CUSTOM_DISTORTION_FACTOR, lensId), value)
    }

    fun getCustomScaleFactor(): Float = getFloatWithValidation(
        KEY_CUSTOM_SCALE_FACTOR,
        DEFAULT_SCALE_FACTOR,
        MIN_SCALE_FACTOR,
        MAX_SCALE_FACTOR / 2f + MIN_SCALE_FACTOR
    )

    fun saveCustomScaleFactor(value: Float) {
        save(KEY_CUSTOM_SCALE_FACTOR, value)
    }

    fun getCustomAnimationTime(): Long {
        val value = readLong(KEY_CUSTOM_ANIMATION_TIME, DEFAULT_ANIMATION_TIME)
        val max = MAX_ANIMATION_TIME / 2L + MIN_ANIMATION_TIME
        return value.coerceIn(MIN_ANIMATION_TIME, max)
    }

    fun saveCustomAnimationTime(value: Long) {
        save(KEY_CUSTOM_ANIMATION_TIME, value)
    }

    /** True once the user has saved a Custom preset at least once, on any lens. */
    fun hasCustomPreset(): Boolean = prefs.contains(KEY_CUSTOM_SCALE_FACTOR)

    private fun getFloatWithValidation(name: String?, defaultValue: Float, minValue: Float, maxValue: Float): Float {
        val value = readFloat(name, defaultValue)
        return when {
            value < minValue -> {
                save(name, minValue)
                minValue
            }
            value > maxValue -> {
                save(name, maxValue)
                maxValue
            }
            else -> value
        }
    }
}
