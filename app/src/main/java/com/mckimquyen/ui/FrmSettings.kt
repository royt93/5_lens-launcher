package com.mckimquyen.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButtonToggleGroup
import com.mckimquyen.R
import com.mckimquyen.enums.BackgroundMode
import com.mckimquyen.enums.LauncherMode
import com.mckimquyen.ext.searchIconPack
import com.mckimquyen.itf.SettingsInterface
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.EdgeSwipeMode
import com.mckimquyen.util.HapticIntensity
import com.mckimquyen.util.LensPhysicsPolicy
import com.mckimquyen.util.SafeColor
import com.mckimquyen.util.UtilLauncher
import com.mckimquyen.util.UtilNightModeUtil
import com.mckimquyen.util.UtilIconPackManager
import com.mckimquyen.ui.settings.ResetApplier
import com.mckimquyen.ui.settings.ResetEntries
import com.mckimquyen.ui.settings.ResetEntry
import com.mckimquyen.util.UtilSettings

class FrmSettings : Fragment(), SettingsInterface {
    companion object {
        fun newInstance() = FrmSettings()

        // UI-026: text shown when a stored color is unusable; matches UtilSettings' defaults.
        private const val DEFAULT_HIGHLIGHT_DISPLAY_HEX = "#F50057"
        private const val DEFAULT_BACKGROUND_DISPLAY_HEX = "#F8BBD0"
    }

    private var tvSelectedHomeLauncher: TextView? = null
    private var tvSelectedIconPack: TextView? = null
    private var tvSelectedNightMode: TextView? = null
    private var tvSelectedBackground: TextView? = null
    private var ivSelectedBackgroundColor: ImageView? = null
    private var tvSelectedHighlightColor: TextView? = null
    private var ivSelectedHighlightColor: ImageView? = null
    private var swVibrateAppHover: SwitchCompat? = null
    private var swVibrateAppLaunch: SwitchCompat? = null
    private var groupHapticIntensity: MaterialButtonToggleGroup? = null
    // Guards against assignValues()'s programmatic check() firing a preview haptic.
    private var bindingHapticGroup = false
    @VisibleForTesting internal var onPreviewHapticPerformed: ((Int) -> Unit)? = null
    private var swShowNameAppHover: SwitchCompat? = null
    private var swShowNewAppTag: SwitchCompat? = null
    private var swShowNotificationBadges: SwitchCompat? = null
    private var swShowTouchSelection: SwitchCompat? = null
    private var swShowFocusHalo: SwitchCompat? = null
    private var swShowSearchBar: SwitchCompat? = null
    private var swRecentAppsPanel: SwitchCompat? = null
    private var swKeepScreenOn: SwitchCompat? = null
    private var swCleanLensMode: SwitchCompat? = null
    private var tvShowSearchBarDependencyHint: TextView? = null
    private var swDepthOfField: SwitchCompat? = null
    private var swLensVignette: SwitchCompat? = null
    private var swFocusPeaking: SwitchCompat? = null
    private var swChromaticAberration: SwitchCompat? = null
    private var swLensInertia: SwitchCompat? = null
    private var swFocusSnap: SwitchCompat? = null
    private var swFocusMagnify: SwitchCompat? = null
    private var swNeighbourLabels: SwitchCompat? = null
    private var swRecentDots: SwitchCompat? = null
    private var swSmartFocus: SwitchCompat? = null
    private var tvSelectedSearchHint: TextView? = null
    private var swEnableT9SearchKeypad: SwitchCompat? = null
    private var swQuickActionCalculator: SwitchCompat? = null
    private var swQuickActionUnit: SwitchCompat? = null
    private var swQuickActionTimer: SwitchCompat? = null
    private var swQuickActionBattery: SwitchCompat? = null
    private var swQuickActionSettings: SwitchCompat? = null
    private var utilSettings: UtilSettings? = null
    private var cachedHomeLauncherLabel: String? = null
    private var homeLauncherLabelDirty = true
    @androidx.annotation.VisibleForTesting
    internal var launcherResolveCountForTest = 0
        private set
    // FISH-008 Phase 3: Smart Focus is per-lens; this switch always targets the lens the home
    // screen is currently on (re-read in assignValues, which onResume already calls).
    private var activeLensId: String = LensWorkspace.DEFAULT_LENS_ID
    private var tvVipStatusSummary: TextView? = null
    private var tvSelectedLanguage: TextView? = null
    private var tvSelectedLauncherMode: TextView? = null
    private var tvSelectedEdgeSwipeMode: TextView? = null

    /** Test seam so a widget test can reach the shown dialog - same pattern as ActHome.lensDialog. */
    @VisibleForTesting
    internal var edgeSwipeDialogForTest: androidx.appcompat.app.AlertDialog? = null

    /** Test seam so a widget test can reach the shown dialog - same pattern as
     *  AppAdapter.folderDialog / ActHome.lensDialog. */
    @androidx.annotation.VisibleForTesting
    internal var searchHintDialog: androidx.appcompat.app.AlertDialog? = null

    private var launcherModeDialog: androidx.appcompat.app.AlertDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.frm_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        utilSettings = UtilSettings(requireContext())
        setupViews(view)
        assignValues()
    }

    override fun onResume() {
        super.onResume()
        assignValues()
    }

    override fun onStop() {
        homeLauncherLabelDirty = true
        super.onStop()
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        (context as? ActSettings)?.setSettingsInterface(this)
    }

    private fun setupViews(view: View) {
        tvSelectedHomeLauncher = view.findViewById(R.id.tvSelectedHomeLauncher)
        tvSelectedIconPack = view.findViewById(R.id.tvSelectedIconPack)
        tvSelectedNightMode = view.findViewById(R.id.tvSelectedNightMode)
        tvSelectedBackground = view.findViewById(R.id.tvSelectedBackground)
        ivSelectedBackgroundColor = view.findViewById(R.id.ivSelectedBackgroundColor)
        tvSelectedHighlightColor = view.findViewById(R.id.tvSelectedHighlightColor)
        ivSelectedHighlightColor = view.findViewById(R.id.ivSelectedHighlightColor)
        swVibrateAppHover = view.findViewById(R.id.swVibrateAppHover)
        swVibrateAppLaunch = view.findViewById(R.id.swVibrateAppLaunch)
        groupHapticIntensity = view.findViewById(R.id.groupHapticIntensity)
        swShowNameAppHover = view.findViewById(R.id.swShowNameAppHover)
        swShowNewAppTag = view.findViewById(R.id.swShowNewAppTag)
        swShowNotificationBadges = view.findViewById(R.id.swShowNotificationBadges)
        swShowTouchSelection = view.findViewById(R.id.swShowTouchSelection)
        swShowFocusHalo = view.findViewById(R.id.swShowFocusHalo)
        swShowSearchBar = view.findViewById(R.id.swShowSearchBar)
        swRecentAppsPanel = view.findViewById(R.id.swRecentAppsPanel)
        swKeepScreenOn = view.findViewById(R.id.swKeepScreenOn)
        swCleanLensMode = view.findViewById(R.id.swCleanLensMode)
        tvShowSearchBarDependencyHint = view.findViewById(R.id.tvShowSearchBarDependencyHint)
        swDepthOfField = view.findViewById(R.id.swDepthOfField)
        swLensVignette = view.findViewById(R.id.swLensVignette)
        swFocusPeaking = view.findViewById(R.id.swFocusPeaking)
        swChromaticAberration = view.findViewById(R.id.swChromaticAberration)
        swLensInertia = view.findViewById(R.id.swLensInertia)
        swFocusSnap = view.findViewById(R.id.swFocusSnap)
        swFocusMagnify = view.findViewById(R.id.swFocusMagnify)
        swNeighbourLabels = view.findViewById(R.id.swNeighbourLabels)
        swRecentDots = view.findViewById(R.id.swRecentDots)
        swSmartFocus = view.findViewById(R.id.swSmartFocus)
        tvSelectedSearchHint = view.findViewById(R.id.tvSelectedSearchHint)
        swEnableT9SearchKeypad = view.findViewById(R.id.swEnableT9SearchKeypad)
        swQuickActionCalculator = view.findViewById(R.id.swQuickActionCalculator)
        swQuickActionUnit = view.findViewById(R.id.swQuickActionUnit)
        swQuickActionTimer = view.findViewById(R.id.swQuickActionTimer)
        swQuickActionBattery = view.findViewById(R.id.swQuickActionBattery)
        swQuickActionSettings = view.findViewById(R.id.swQuickActionSettings)
        tvVipStatusSummary = view.findViewById(R.id.tvVipStatusSummary)
        tvSelectedLanguage = view.findViewById(R.id.tvSelectedLanguage)

        view.findViewById<View>(R.id.llLanguage).setOnClickListener {
            showLanguagePicker()
        }

        view.findViewById<View>(R.id.llVipPremium).setOnClickListener {
            (activity as? ActSettings)?.navigateToVipTab()
        }

        view.findViewById<View>(R.id.llHomeLauncher).setOnClickListener {
            showHomeLauncherChooser()
        }

        view.findViewById<View>(R.id.llPrivacyOptions).setOnClickListener {
            activity?.let { host ->
                com.roy.sdkadbmob.AdManager.showConsentFormIfAvailable(host) { bindPrivacyOptionsRow() }
            }
        }
        view.findViewById<View>(R.id.llIconPack).setOnClickListener {
            showIconPackDialog()
        }
        view.findViewById<View>(R.id.btGetMoreIconPacks).setOnClickListener {
            activity?.searchIconPack()
        }
        tvSelectedLauncherMode = view.findViewById(R.id.tvSelectedLauncherMode)
        tvSelectedEdgeSwipeMode = view.findViewById(R.id.tvSelectedEdgeSwipeMode)
        view.findViewById<View>(R.id.llLauncherMode).setOnClickListener {
            showLauncherModeDialog()
        }
        view.findViewById<View>(R.id.llEdgeSwipeMode).setOnClickListener {
            showEdgeSwipeModeDialog()
        }
        view.findViewById<View>(R.id.llNightMode).setOnClickListener {
            showNightModeChooser()
        }
        view.findViewById<View>(R.id.llBackground).setOnClickListener {
            showBackgroundDialog()
        }
        view.findViewById<View>(R.id.llHighlightColor).setOnClickListener {
            showHighlightColorDialog()
        }
        view.findViewById<View>(R.id.llResetPermissionPrompts).setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            val changed = com.mckimquyen.search.PermissionAskedFlags.resetAll(ctx)
            android.widget.Toast.makeText(
                ctx,
                if (changed) R.string.toast_permission_prompts_reset else R.string.toast_permission_prompts_nothing,
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        view.findViewById<View>(R.id.llExportLayout).setOnClickListener {
            (activity as? ActSettings)?.exportLayout()
        }
        view.findViewById<View>(R.id.llImportLayout).setOnClickListener {
            (activity as? ActSettings)?.importLayout()
        }
        // Empty click listeners to prevent parent click events
        view.findViewById<View>(R.id.rlSwitchVibrateAppHoverParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchVibrateAppLaunchParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchShowNameAppHoverParent).setOnClickListener(null)
        view.findViewById<View>(R.id.swShowNewAppTagParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchShowNotificationBadgesParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchShowTouchSelectionParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchShowSearchBarParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchRecentAppsPanelParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchKeepScreenOnParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchDepthOfFieldParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchLensVignetteParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchFocusPeakingParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchChromaticAberrationParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchLensInertiaParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchSmartFocusParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchQuickActionCalculatorParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchQuickActionUnitParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchQuickActionTimerParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchQuickActionBatteryParent).setOnClickListener(null)
        view.findViewById<View>(R.id.rlSwitchQuickActionSettingsParent).setOnClickListener(null)

        view.findViewById<View>(R.id.llSearchHintText).setOnClickListener {
            showSearchHintDialog()
        }

        swVibrateAppHover?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_VIBRATE_APP_HOVER, isChecked)
            updateHapticIntensityEnabled()
        }
        swVibrateAppLaunch?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_VIBRATE_APP_LAUNCH, isChecked)
            updateHapticIntensityEnabled()
        }
        groupHapticIntensity?.addOnButtonCheckedListener { group, checkedId, isChecked ->
            if (bindingHapticGroup || !isChecked) return@addOnButtonCheckedListener
            val level = hapticLevelForButton(checkedId)
            utilSettings?.saveHapticIntensity(level)
            previewHaptic(group, level)
        }
        swEnableT9SearchKeypad?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.saveEnableT9SearchKeypad(isChecked)
        }
        swShowNameAppHover?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_NAME_APP_HOVER, isChecked)
        }
        swShowNewAppTag?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_NEW_APP_TAG, isChecked)
        }
        swShowNotificationBadges?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES, isChecked)
            if (bindingValues) return@setOnCheckedChangeListener
            // UI-024 fix: an already-bound Apps-tab row must hide/show its badge immediately -
            // see AppEventManager.notificationBadgeSettingChanged's doc for why this can't
            // reuse the appsEdited/appsLoaded pipeline (DiffUtil sees no data change here).
            com.mckimquyen.services.AppEventManager.notifyNotificationBadgeSettingChanged()
        }
        swShowTouchSelection?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_TOUCH_SELECTION, isChecked)
        }
        swShowFocusHalo?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_FOCUS_HALO, isChecked)
        }
        swShowSearchBar?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_SHOW_SEARCH_BAR, isChecked)
        }
        swRecentAppsPanel?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_RECENT_APPS_QUICK_PANEL_ENABLED, isChecked)
        }
        swKeepScreenOn?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_KEEP_SCREEN_ON, isChecked)
        }
        swCleanLensMode?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_CLEAN_LENS_MODE, isChecked)
            updateSearchBarDependencyUi(isChecked)
            if (bindingValues) return@setOnCheckedChangeListener
            // ActHome observes appsEdited and refreshes search-bar/lens chrome immediately.
            com.mckimquyen.services.AppEventManager.notifyAppsEdited()
        }
        swDepthOfField?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_DEPTH_OF_FIELD, isChecked)
        }
        swLensVignette?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_LENS_VIGNETTE, isChecked)
        }
        swFocusPeaking?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_FOCUS_PEAKING, isChecked)
        }
        swChromaticAberration?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_CHROMATIC_ABERRATION, isChecked)
        }
        swLensInertia?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_LENS_INERTIA, isChecked)
        }
        swFocusSnap?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_FOCUS_SNAP, isChecked)
        }
        swFocusMagnify?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_FOCUS_MAGNIFY, isChecked)
        }
        swNeighbourLabels?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_NEIGHBOUR_LABELS, isChecked)
        }
        swRecentDots?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_RECENT_DOTS, isChecked)
        }
        swSmartFocus?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.saveSmartFocusBias(activeLensId, isChecked)
            if (bindingValues) return@setOnCheckedChangeListener
            com.mckimquyen.services.AppEventManager.notifyAppsEdited()
        }
        swQuickActionCalculator?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_QUICK_ACTION_CALCULATOR, isChecked)
        }
        swQuickActionUnit?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_QUICK_ACTION_UNIT, isChecked)
        }
        swQuickActionTimer?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_QUICK_ACTION_TIMER, isChecked)
        }
        swQuickActionBattery?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_QUICK_ACTION_BATTERY, isChecked)
        }
        swQuickActionSettings?.setOnCheckedChangeListener { _, isChecked ->
            utilSettings?.save(UtilSettings.KEY_QUICK_ACTION_SETTINGS, isChecked)
        }
    }

    private fun showSearchHintDialog() {
        val context = requireContext()
        val current = utilSettings?.getString(UtilSettings.KEY_SEARCH_HINT_TEXT).orEmpty()
        val input = android.widget.EditText(context).apply {
            // UI-023: a programmatic View with no id is skipped by onSaveInstanceState, so the
            // typed hint would be lost on a config change - same fix already applied to the
            // lens-rename and Set-folder dialogs.
            id = android.R.id.edit
            setText(current)
            hint = getString(R.string.search_apps_hint)
            setSelection(text.length)
        }
        val paddingPx = (16 * resources.displayMetrics.density).toInt()
        val container = android.widget.FrameLayout(context).apply {
            setPadding(paddingPx, paddingPx / 2, paddingPx, 0)
            addView(input)
        }
        searchHintDialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setTitle(R.string.setting_search_hint_title)
            .setView(container)
            .setPositiveButton(R.string.done) { _, _ ->
                utilSettings?.save(UtilSettings.KEY_SEARCH_HINT_TEXT, input.text.toString().trim())
                assignValues()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Clean mode already suppresses the search bar, so disable its redundant user preference. */
    private fun updateSearchBarDependencyUi(cleanMode: Boolean) {
        swShowSearchBar?.isEnabled = !cleanMode
        tvShowSearchBarDependencyHint?.visibility = if (cleanMode) View.VISIBLE else View.GONE
    }

    private fun TextView?.setTextIfChanged(value: CharSequence?) {
        if (this != null && text.toString() != value?.toString().orEmpty()) text = value
    }

    private fun ImageView?.setColorIfChanged(color: Int) {
        if (this == null) return
        val current = drawable as? GradientDrawable
        if (current?.color?.defaultColor == color) return
        setImageDrawable(GradientDrawable().apply {
            setColor(color)
            cornerRadius = resources.getDimension(R.dimen.radius_highlight_color_switch)
        })
    }

    private fun bindPrivacyOptionsRow() {
        val root = view ?: return
        val visible = com.mckimquyen.ui.settings.PrivacyOptionsPolicy.isVisibleNow()
        val visibility = if (visible) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.llPrivacyOptions)?.visibility = visibility
        root.findViewById<View>(R.id.dividerPrivacyOptions)?.visibility = visibility
    }

    /** Set while saved values are written into the widgets, so their listeners do not announce a user edit. */
    private var bindingValues = false

    private fun assignValues() {
        bindingValues = true
        try {
            bindSavedValues()
        } finally {
            bindingValues = false
        }
    }

    private fun bindSavedValues() {
        utilSettings?.let { us ->
            bindPrivacyOptionsRow()
            val isVip = com.roy.sdkadbmob.AdManager.isVIPMember()
            tvVipStatusSummary?.text = if (isVip) getString(R.string.vip_active) else getString(R.string.vip_free_user)

            val iconPacks = activity?.application?.let { app ->
                (app as? com.mckimquyen.app.RApplication)?.iconPackManager
                    ?.getAvailableIconPacksWithIcons(false, app)
            } ?: UtilIconPackManager().getAvailableIconPacksWithIcons(false, activity?.application)
            val selectedPackageName = us.iconPackPackageName(iconPacks)
            val selectedPack = iconPacks.firstOrNull { it.mPackageName == selectedPackageName }
            tvSelectedIconPack.setTextIfChanged(when {
                selectedPackageName == UtilSettings.DEFAULT_ICON_PACK_PACKAGE_NAME ->
                    getString(R.string.setting_default_icon_pack)
                selectedPack != null -> selectedPack.mName
                else -> us.getString(UtilSettings.KEY_ICON_PACK_LABEL_NAME)
                    ?.takeIf { it != UtilSettings.DEFAULT_ICON_PACK_LABEL_NAME }
                    ?: getString(R.string.setting_default_icon_pack)
            })

            // UI-026: stored colors can be empty or malformed (imported backup, edited prefs).
            val highlightColorFull = us.getString(UtilSettings.KEY_HIGHLIGHT_COLOR)
            tvSelectedHighlightColor.setTextIfChanged(
                SafeColor.displayHex(highlightColorFull, DEFAULT_HIGHLIGHT_DISPLAY_HEX)
            )

            val homeLauncher = if (homeLauncherLabelDirty || cachedHomeLauncherLabel == null) {
                val currentActivity = activity
                val resolved = currentActivity?.let {
                    launcherResolveCountForTest++
                    UtilLauncher.getNameHomeLauncher(it.application, it)
                }.orEmpty()
                cachedHomeLauncherLabel = resolved
                homeLauncherLabelDirty = false
                resolved
            } else {
                cachedHomeLauncherLabel.orEmpty()
            }
            tvSelectedHomeLauncher.setTextIfChanged(homeLauncher)
            tvSelectedNightMode.setTextIfChanged(UtilNightModeUtil.getNightModeDisplayName(resources, us.nightMode))

            // Background setup
            if (us.backgroundMode == BackgroundMode.COLOR) {
                val backgroundColorFull = us.getString(UtilSettings.KEY_BACKGROUND_COLOR)
                tvSelectedBackground.setTextIfChanged(
                    SafeColor.displayHex(backgroundColorFull, DEFAULT_BACKGROUND_DISPLAY_HEX)
                )
                ivSelectedBackgroundColor?.isVisible = true
                ivSelectedBackgroundColor.setColorIfChanged(us.backgroundColorInt())
            } else {
                tvSelectedBackground.setTextIfChanged(resources.getStringArray(R.array.backgrounds)
                    .getOrNull(BackgroundMode.WALLPAPER.ordinal))
                ivSelectedBackgroundColor?.isVisible = false
            }
            ivSelectedHighlightColor.setColorIfChanged(us.highlightColorInt())

            // Switches
            swVibrateAppHover?.isChecked = us.getBoolean(UtilSettings.KEY_VIBRATE_APP_HOVER)
            swVibrateAppLaunch?.isChecked = us.getBoolean(UtilSettings.KEY_VIBRATE_APP_LAUNCH)
            bindingHapticGroup = true
            groupHapticIntensity?.check(buttonForHapticLevel(us.getHapticIntensity()))
            bindingHapticGroup = false
            updateHapticIntensityEnabled()
            swShowNameAppHover?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_NAME_APP_HOVER)
            swShowNewAppTag?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_NEW_APP_TAG)
            swShowNotificationBadges?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES)
            swShowTouchSelection?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_TOUCH_SELECTION)
            swShowFocusHalo?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_FOCUS_HALO)
            swShowSearchBar?.isChecked = us.getBoolean(UtilSettings.KEY_SHOW_SEARCH_BAR)
            swRecentAppsPanel?.isChecked = us.getBoolean(UtilSettings.KEY_RECENT_APPS_QUICK_PANEL_ENABLED)
            swKeepScreenOn?.isChecked = us.getBoolean(UtilSettings.KEY_KEEP_SCREEN_ON)
            val cleanMode = us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE)
            swCleanLensMode?.isChecked = cleanMode
            updateSearchBarDependencyUi(cleanMode)
            swDepthOfField?.isChecked = us.getBoolean(UtilSettings.KEY_DEPTH_OF_FIELD)
            swLensVignette?.isChecked = us.getBoolean(UtilSettings.KEY_LENS_VIGNETTE)
            swFocusPeaking?.isChecked = us.getBoolean(UtilSettings.KEY_FOCUS_PEAKING)
            swChromaticAberration?.isChecked = us.getBoolean(UtilSettings.KEY_CHROMATIC_ABERRATION)
            swLensInertia?.isChecked = us.getBoolean(UtilSettings.KEY_LENS_INERTIA)
            swFocusSnap?.isChecked = us.getBoolean(UtilSettings.KEY_FOCUS_SNAP)
            swFocusMagnify?.isChecked = us.getBoolean(UtilSettings.KEY_FOCUS_MAGNIFY)
            swNeighbourLabels?.isChecked = us.getBoolean(UtilSettings.KEY_NEIGHBOUR_LABELS)
            swRecentDots?.isChecked = us.getBoolean(UtilSettings.KEY_RECENT_DOTS)
            activeLensId = us.getString(UtilSettings.KEY_ACTIVE_LENS_ID) ?: LensWorkspace.DEFAULT_LENS_ID
            swSmartFocus?.isChecked = us.isSmartFocusBias(activeLensId)
            swQuickActionCalculator?.isChecked = us.getBoolean(UtilSettings.KEY_QUICK_ACTION_CALCULATOR)
            swQuickActionUnit?.isChecked = us.getBoolean(UtilSettings.KEY_QUICK_ACTION_UNIT)
            swQuickActionTimer?.isChecked = us.getBoolean(UtilSettings.KEY_QUICK_ACTION_TIMER)
            swQuickActionBattery?.isChecked = us.getBoolean(UtilSettings.KEY_QUICK_ACTION_BATTERY)
            swQuickActionSettings?.isChecked = us.getBoolean(UtilSettings.KEY_QUICK_ACTION_SETTINGS)
            val customHint = us.getString(UtilSettings.KEY_SEARCH_HINT_TEXT)
            tvSelectedSearchHint.setTextIfChanged(if (customHint.isNullOrEmpty()) {
                getString(R.string.setting_search_hint_default)
            } else {
                customHint
            })
            swEnableT9SearchKeypad?.isChecked = us.getEnableT9SearchKeypad()

            // Launcher Mode (FEAT-003)
            val currentMode = us.getLauncherMode()
            tvSelectedLauncherMode.setTextIfChanged(getString(currentMode.displayNameResId))
            tvSelectedEdgeSwipeMode.setTextIfChanged(edgeSwipeModeLabel(us.getEdgeSwipeMode()))

            // Language
            val currentLang = com.mckimquyen.util.LocaleHelper.getLanguage(requireContext())
            val matchingLang = com.mckimquyen.util.LocaleHelper.supportedLanguages.firstOrNull { it.code == currentLang }
            if (matchingLang != null) {
                tvSelectedLanguage.setTextIfChanged(getString(R.string.language_display_format, matchingLang.flag, matchingLang.nativeName))
            } else {
                tvSelectedLanguage.setTextIfChanged(currentLang)
            }
        }
    }

    private fun edgeSwipeModeLabel(mode: EdgeSwipeMode): String = getString(
        when (mode) {
            EdgeSwipeMode.OFF -> R.string.edge_swipe_mode_off
            EdgeSwipeMode.BOTH -> R.string.edge_swipe_mode_both
            EdgeSwipeMode.RIGHT_ONLY -> R.string.edge_swipe_mode_right
            EdgeSwipeMode.LEFT_ONLY -> R.string.edge_swipe_mode_left
        }
    )

    private fun showEdgeSwipeModeDialog() {
        val modes = EdgeSwipeMode.entries.toTypedArray()
        val labels = modes.map(::edgeSwipeModeLabel).toTypedArray()
        val currentMode = utilSettings?.getEdgeSwipeMode() ?: EdgeSwipeMode.BOTH
        val checkedIndex = modes.indexOf(currentMode).coerceAtLeast(0)

        edgeSwipeDialogForTest = com.google.android.material.dialog.MaterialAlertDialogBuilder(
            requireContext(), R.style.MaterialYouDialogTheme
        )
            .setTitle(R.string.setting_edge_swipe_lens_switch)
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                val selectedMode = modes.getOrNull(which) ?: return@setSingleChoiceItems
                utilSettings?.saveEdgeSwipeMode(selectedMode)
                tvSelectedEdgeSwipeMode?.text = edgeSwipeModeLabel(selectedMode)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        edgeSwipeDialogForTest?.show()
    }

    private fun showLauncherModeDialog() {
        val modes = LauncherMode.entries.toTypedArray()
        val currentMode = utilSettings?.getLauncherMode() ?: LauncherMode.FISHEYE
        val currentIndex = modes.indexOf(currentMode).coerceAtLeast(0)
        val itemLabels = modes.map { getString(it.displayNameResId) }.toTypedArray()

        launcherModeDialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.MaterialYouDialogTheme)
            .setTitle(R.string.setting_launcher_mode)
            .setSingleChoiceItems(itemLabels, currentIndex) { dialog, which ->
                val selectedMode = modes[which]
                utilSettings?.setLauncherMode(selectedMode)
                tvSelectedLauncherMode?.setText(selectedMode.displayNameResId)
                com.mckimquyen.services.AppEventManager.notifyAppsEdited()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showIconPackDialog() {
        (activity as? ActSettings)?.showIconPackDialog()
    }

    private fun showHomeLauncherChooser() {
        (activity as? ActSettings)?.showHomeLauncherChooser()
    }

    private fun showNightModeChooser() {
        (activity as? ActSettings)?.showNightModeChooser()
    }

    private fun showBackgroundDialog() {
        (activity as? ActSettings)?.showBackgroundDialog()
    }

    private fun showHighlightColorDialog() {
        (activity as? ActSettings)?.showHighlightColorDialog()
    }

    private fun hapticLevelForButton(buttonId: Int): HapticIntensity = when (buttonId) {
        R.id.btnHapticLight -> HapticIntensity.LIGHT
        R.id.btnHapticStrong -> HapticIntensity.STRONG
        else -> HapticIntensity.MEDIUM
    }

    private fun buttonForHapticLevel(level: HapticIntensity): Int = when (level) {
        HapticIntensity.LIGHT -> R.id.btnHapticLight
        HapticIntensity.MEDIUM -> R.id.btnHapticMedium
        HapticIntensity.STRONG -> R.id.btnHapticStrong
    }

    /** The row only matters while at least one haptic is on. */
    private fun updateHapticIntensityEnabled() {
        val group = groupHapticIntensity ?: return
        val anyOn = swVibrateAppHover?.isChecked == true || swVibrateAppLaunch?.isChecked == true
        group.isEnabled = anyOn
        for (i in 0 until group.childCount) group.getChildAt(i).isEnabled = anyOn
    }

    private fun previewHaptic(anchor: View, level: HapticIntensity) {
        val ctx = context ?: return
        if (LensPhysicsPolicy.shouldReduceLensMotion(ctx)) return

        // FISH-020: use VibrationEffect on API 26+, fallback to performHapticFeedback on API 25
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val vibrator = ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                try {
                    val effect = android.os.VibrationEffect.createOneShot(level.duration, level.amplitude)
                    vibrator.vibrate(effect)
                    onPreviewHapticPerformed?.invoke(level.amplitude)
                } catch (e: Exception) {
                    // Gracefully handle any vibrator errors; fall back to legacy
                    anchor.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                }
            }
        } else {
            // API 25: fallback to performHapticFeedback
            anchor.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            onPreviewHapticPerformed?.invoke(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    /** Writes this tab's defaults and refreshes what is on screen. */
    override fun onDefaultsReset() {
        utilSettings?.let { us -> ResetApplier.apply(us, ResetEntries.settings(us, activeLensId)) }
        onResetStateChanged()
    }

    override fun resetEntries(): List<ResetEntry> =
        utilSettings?.let { ResetEntries.settings(it, activeLensId) }.orEmpty()

    override fun onResetStateChanged() {
        com.mckimquyen.services.AppEventManager.notifyAppsUpdated()
        (activity as? ActSettings)?.sendNightModeBroadcast()
        // No view (fragment not shown or already destroyed): the prefs are right, there is nothing to repaint.
        if (view != null) assignValues()
    }

    override fun onValuesUpdated() {
        assignValues()
    }

    override fun onHomeLauncherChooserStarted() {
        homeLauncherLabelDirty = true
    }

    private fun showLanguagePicker() {
        val dialog = LanguageBottomSheetDialogFragment()
        dialog.setOnLanguageSelectedListener(object : LanguageBottomSheetDialogFragment.OnLanguageSelectedListener {
            override fun onLanguageSelected(languageCode: String) {
                activity?.recreate()
            }
        })
        dialog.show(parentFragmentManager, "LanguageBottomSheet")
    }

    override fun onDestroyView() {
        tvSelectedHomeLauncher = null
        tvSelectedIconPack = null
        tvSelectedNightMode = null
        tvSelectedBackground = null
        ivSelectedBackgroundColor = null
        tvSelectedHighlightColor = null
        ivSelectedHighlightColor = null
        swVibrateAppHover = null
        swVibrateAppLaunch = null
        groupHapticIntensity?.clearOnButtonCheckedListeners()
        groupHapticIntensity = null
        onPreviewHapticPerformed = null
        swShowNameAppHover = null
        swShowNewAppTag = null
        swShowNotificationBadges = null
        swShowTouchSelection = null
        swShowFocusHalo = null
        swShowSearchBar = null
        swRecentAppsPanel = null
        swKeepScreenOn = null
        swCleanLensMode = null
        tvShowSearchBarDependencyHint = null
        swDepthOfField = null
        swLensVignette = null
        swFocusPeaking = null
        swChromaticAberration = null
        swLensInertia = null
        swFocusSnap = null
        swFocusMagnify = null
        swNeighbourLabels = null
        swRecentDots = null
        swSmartFocus = null
        tvSelectedSearchHint = null
        swEnableT9SearchKeypad = null
        swQuickActionCalculator = null
        swQuickActionUnit = null
        swQuickActionTimer = null
        swQuickActionBattery = null
        swQuickActionSettings = null
        tvVipStatusSummary = null
        tvSelectedLanguage = null
        tvSelectedLauncherMode = null
        tvSelectedEdgeSwipeMode = null
        edgeSwipeDialogForTest?.dismiss()
        edgeSwipeDialogForTest = null
        // UI-028: a still-showing dialog would keep the destroyed Activity's decor view alive.
        searchHintDialog?.dismiss()
        searchHintDialog = null
        launcherModeDialog?.dismiss()
        launcherModeDialog = null
        utilSettings = null
        super.onDestroyView()
    }
}
