package com.mckimquyen.ui;

import static com.mckimquyen.ext.ActivityKt.likeFacebookFanpage;
import static com.mckimquyen.ext.ActivityKt.moreApp;
import static com.mckimquyen.ext.ActivityKt.rateApp;
import static com.mckimquyen.ext.ActivityKt.shareApp;
import static com.mckimquyen.ext.ContextKt.openUrlInBrowser;
import static com.mckimquyen.ext.ContextKt.showDialog2;
import static com.mckimquyen.util.CKt.URL_POLICY_NOTION;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.drawable.GradientDrawable;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.mckimquyen.util.Logger;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.app.AlertDialog;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.mckimquyen.BuildConfig;
import com.mckimquyen.R;
import com.mckimquyen.adt.FragmentPagerAdapter;
import com.mckimquyen.app.RAppsSingleton;
import com.mckimquyen.enums.BackgroundMode;
import com.mckimquyen.enums.SortType;
import com.mckimquyen.ext.ActivityKt;
import com.mckimquyen.ext.InFlightGate;
import com.mckimquyen.ext.SafeClickListener;
import com.mckimquyen.ext.SafeClickListenerKt;
import com.mckimquyen.itf.AppsInterface;
import com.mckimquyen.itf.LensInterface;
import com.mckimquyen.itf.SettingsInterface;
import com.mckimquyen.model.App;
import com.mckimquyen.model.LayoutBackupParseResult;
import com.mckimquyen.model.LayoutBackup;
import com.mckimquyen.model.LayoutBackup;
import com.mckimquyen.util.LayoutBackupIo;
import com.mckimquyen.util.LayoutImportApplier;
import com.mckimquyen.util.WorkspaceBackupImportResult;
import com.mckimquyen.util.WorkspaceBackupImportResult;
import com.mckimquyen.util.UIUtils;
import com.mckimquyen.services.AppEventManager;
import com.mckimquyen.services.BroadcastReceivers;
import com.mckimquyen.util.UtilIconPackManager;
import com.mckimquyen.util.UtilLauncher;
import com.mckimquyen.util.UtilNightModeUtil;
import com.mckimquyen.util.UtilSettings;

import com.mckimquyen.ui.settings.SettingsAdVipDelegate;
import com.mckimquyen.util.AdSdkInitializer;
import com.mckimquyen.ui.settings.ResetEntry;
import com.mckimquyen.ui.settings.ResetFlow;
import com.mckimquyen.ui.settings.ResetPlan;
import com.mckimquyen.ui.settings.ResetStore;
import com.mckimquyen.ui.settings.ResetValueFormatter;
import com.mckimquyen.ui.settings.SettingsDialogCoordinator;
import com.mckimquyen.ui.settings.SettingsIntentHelper;
import com.mckimquyen.ui.settings.SettingsMenuAction;
import com.mckimquyen.ui.settings.SettingsMenuDispatcher;
import com.mckimquyen.ui.settings.SettingsMenuHost;
import com.mckimquyen.ui.settings.SettingsMenuResolver;
import com.roy.sdkadbmob.AdManager;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

import kotlin.Unit;

// ARCH-001: Decomposed complex controller with dedicated collaborators
public class ActSettings extends ActBase implements SettingsMenuHost {

    private static final String TAG_COLOR_BACKGROUND = "BackgroundColor";
    private static final String TAG_COLOR_HIGHLIGHT = "HighlightColor";
    Toolbar toolbar;
    TabLayout tabs;
    ViewPager2 viewpager;
    FloatingActionButton fabSort;
    LinearLayout flAdOpenApp;
    private View adView = null;
    private ViewPager2.OnPageChangeCallback pageChangeCallback;
    private TabLayoutMediator tabLayoutMediator;

    private final SettingsDialogCoordinator dialogCoordinator = new SettingsDialogCoordinator();
    private final SettingsAdVipDelegate adVipDelegate = new SettingsAdVipDelegate();
    private SettingsMenuDispatcher menuDispatcher;

    // FEAT-006: field initializers run during construction, well before onStart - the required
    // timing for registerForActivityResult().
    private static final String LAYOUT_EXPORT_FILE_NAME = "lens_launcher_layout.json";
    private static final String LAYOUT_MIME_TYPE = "application/json";

    private final ActivityResultLauncher<String> exportLayoutLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument(LAYOUT_MIME_TYPE), uri -> {
                if (uri != null) onLayoutExportUriPicked(uri);
            });

    private final ActivityResultLauncher<String[]> importLayoutLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) onLayoutImportUriPicked(uri);
            });

    private final com.mckimquyen.util.SystemLensUnlockAuthenticator systemLensUnlockAuthenticator =
            new com.mckimquyen.util.SystemLensUnlockAuthenticator();
    private final ActivityResultLauncher<Intent> lensCredentialLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> systemLensUnlockAuthenticator.onCredentialResult(result.getResultCode() == RESULT_OK));
    {
        systemLensUnlockAuthenticator.setCredentialLauncher(intent -> {
            lensCredentialLauncher.launch(intent);
            return Unit.INSTANCE;
        });
    }

    @androidx.annotation.VisibleForTesting
    com.mckimquyen.util.LensUnlockAuthenticator lensUnlockAuthenticatorForTest;

    private ArrayList<App> listApp;
    private AlertDialog dlgSortType;
    private AlertDialog dlgIconPack;
    private AlertDialog dlgNightMode;
    private AlertDialog dlgBackground;
    private AlertDialog dlgHighlightColor;
    private AlertDialog dlgTerms;
    private AlertDialog resetPreviewDialog;
    private ResetFlow resetFlow;
    AlertDialog layoutImportDialog;
    private LensInterface lensInterface;

    // Flag to prevent showing Terms dialog multiple times in same session
    private boolean hasShownTermsDialog = false;

    public void setLensInterface(LensInterface lensInterface) {
        this.lensInterface = lensInterface;
    }

    private AppsInterface appsInterface;

    public void setAppsInterface(AppsInterface appsInterface) {
        this.appsInterface = appsInterface;
    }

    private SettingsInterface settingsInterface;

    public void setSettingsInterface(SettingsInterface settingsInterface) {
        this.settingsInterface = settingsInterface;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UIUtils.INSTANCE.setupEdgeToEdge1(getWindow());
        setContentView(R.layout.act_settings);
        UIUtils.INSTANCE.setupEdgeToEdge2(findViewById(R.id.rootLayout), true, true);
        AdManager.INSTANCE.setCurrentActivity(this);
        menuDispatcher = new SettingsMenuDispatcher(this);
        setupViews();
        observeAppLoadFailure();

        // Observe app events using LiveData
        AppEventManager.INSTANCE.getAppsLoaded().observe(this, data -> {
            listApp = RAppsSingleton.getInstance().getApps();
            if (appsInterface != null) {
                appsInterface.onAppsUpdated(listApp);
            }
        });

        AppEventManager.INSTANCE.getNightModeChanged().observe(this, data -> updateNightMode());

        checkShowAd();
    }

    private void setupViews() {
        flAdOpenApp = findViewById(R.id.flAdOpenApp);
        applyReadableAdOverlayColors();
        toolbar = findViewById(R.id.toolbar);
        tabs = findViewById(R.id.tabs);
        viewpager = findViewById(R.id.viewpager);
        fabSort = findViewById(R.id.fabSort);

        fabSort.setOnClickListener(view -> showSortTypeDialog());
        findViewById(R.id.btStart).setOnClickListener(new SafeClickListener(SafeClickListenerKt.AD_ACTION_CLICK_INTERVAL_MS, view -> {
            launchApps();
            return Unit.INSTANCE;
        }));

        fabSort.hide();
        setSupportActionBar(toolbar);
        UIUtils.INSTANCE.applyPrimaryBarContrast(getWindow(), toolbar, (com.google.android.material.appbar.MaterialToolbar) toolbar);
        FragmentPagerAdapter mPagerAdapter = new FragmentPagerAdapter(ActSettings.this);
        viewpager.setOffscreenPageLimit(2);
        viewpager.setAdapter(mPagerAdapter);

        // Setup TabLayout with TabLayoutMediator (ViewPager2 requirement)
        tabLayoutMediator = new TabLayoutMediator(tabs, viewpager,
                (tab, position) -> tab.setText(mPagerAdapter.getPageTitle(position)));
        tabLayoutMediator.attach();

        pageChangeCallback = new PageChangeCallback(fabSort);
        viewpager.registerOnPageChangeCallback(pageChangeCallback);
        listApp = Objects.requireNonNull(RAppsSingleton.getInstance()).getApps();

        android.view.View chipVipBadge = findViewById(R.id.chipVipBadge);
        if (chipVipBadge != null) {
            chipVipBadge.setOnClickListener(v -> navigateToVipTab());
        }

        // BUG-1: loadInterstitial moved to checkShowAd() callback — after consent resolved
    }

    /**
     * UI-033: the open-app overlay draws a spinner and a disclosure over ?attr/colorPrimary. With Material You the theme's own on-colour can be
     * under 4.5:1 on that colour (S24U: 3.80:1), so the text and spinner colours are re-chosen from the real contrast. Layout keeps
     * ?attr/colorOnPrimary, which stays the first choice whenever it already reads well.
     */
    private void applyReadableAdOverlayColors() {
        if (flAdOpenApp == null) return;
        int background = com.google.android.material.color.MaterialColors.getColor(flAdOpenApp, androidx.appcompat.R.attr.colorPrimary);
        int preferred = com.google.android.material.color.MaterialColors.getColor(flAdOpenApp, com.google.android.material.R.attr.colorOnPrimary);
        int readable = com.mckimquyen.util.ReadableOnColor.over(background, preferred);
        applyColorToOverlayChildren(flAdOpenApp, readable);
    }

    private static void applyColorToOverlayChildren(android.view.ViewGroup group, int color) {
        for (int i = 0; i < group.getChildCount(); i++) {
            android.view.View child = group.getChildAt(i);
            if (child instanceof android.widget.TextView) {
                ((android.widget.TextView) child).setTextColor(color);
            } else if (child instanceof android.widget.ProgressBar) {
                ((android.widget.ProgressBar) child).setIndeterminateTintList(android.content.res.ColorStateList.valueOf(color));
            } else if (child instanceof android.view.ViewGroup) {
                applyColorToOverlayChildren((android.view.ViewGroup) child, color);
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_settings, menu);

        // Tint all menu icons with colorOnPrimary
        int tintColor = com.google.android.material.color.MaterialColors.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary);
        Drawable overflowIcon = toolbar.getOverflowIcon();
        if (overflowIcon != null) {
            overflowIcon.setTint(tintColor);
        }
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            Drawable icon = item.getIcon();
            if (icon != null) {
                icon.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN);
            }
        }

        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean isVip = AdManager.INSTANCE.isVIPMember() || AdManager.INSTANCE.isVipByKeyActive();
        adVipDelegate.onResume(this, findViewById(R.id.bannerContainer), findViewById(R.id.tvLabelAd), isVip);
        adView = adVipDelegate.getBannerView();
        bindToolbarVipBadge();
        PostAdTarget waitingTarget = PostAdNavigation.INSTANCE.attach(postAdListener);
        if (waitingTarget != null) {
            navigateAfterAd(waitingTarget);
            if (isFinishing()) return;
        }

        // 1. Show Terms and Privacy Policy dialog only once per session
        if (utilSettings != null && !hasShownTermsDialog) {
            boolean hasRead = utilSettings.getBoolean(UtilSettings.KEY_READ_POLICY);
            if (!hasRead) {
                hasShownTermsDialog = true;
                dialogCoordinator.showTermsDialog(
                        this,
                        utilSettings,
                        () -> {
                            openUrlInBrowser(this, URL_POLICY_NOTION, getString(R.string.terms_and_privacy_policy), false);
                            return Unit.INSTANCE;
                        },
                        () -> {
                            if (!isFinishing() && !isDestroyed()) {
                                checkShowLanguagePicker();
                            }
                            return Unit.INSTANCE;
                        }
                );
                dlgTerms = dialogCoordinator.getDlgTerms();
                return;
            }
        }

        // 2. Show language selection dialog if not selected yet on first launch
        checkShowLanguagePicker();
    }

    private void checkShowLanguagePicker() {
        if (isFinishing() || isDestroyed()) return;
        if (!com.mckimquyen.util.LocaleHelper.INSTANCE.isLanguageSelected(this)) {
            if (getSupportFragmentManager().findFragmentByTag("LanguageFirstLaunchBottomSheet") == null) {
                LanguageBottomSheetDialogFragment dialog = new LanguageBottomSheetDialogFragment();
                dialog.setOnLanguageSelectedListener(new LanguageBottomSheetDialogFragment.OnLanguageSelectedListener() {
                    @Override
                    public void onLanguageSelected(@NonNull String languageCode) {
                        recreate();
                    }
                });
                dialog.show(getSupportFragmentManager(), "LanguageFirstLaunchBottomSheet");
            }
        }
    }

    public void navigateToVipTab() {
        startActivity(SettingsIntentHelper.createVipIntent(this));
    }

    private void bindToolbarVipBadge() {
        View chipVipBadge = findViewById(R.id.chipVipBadge);
        if (chipVipBadge != null) {
            boolean isNight = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            boolean isVip = AdManager.INSTANCE.isVIPMember();
            adVipDelegate.bindVipBadge(chipVipBadge, isVip, isNight, () -> {
                navigateToVipTab();
                return Unit.INSTANCE;
            });
        }
    }

    @Override
    protected void onPause() {
        PostAdNavigation.INSTANCE.detach(postAdListener);
        adVipDelegate.onPause();
        dismissAllDialogs();
        super.onPause();
    }

    @Override
    public void launchApps() {
        boolean isDefaultLauncher = UtilLauncher.isDefaultLauncher(getApplication());
        Logger.d("ActSettings", "launchApps - isDefaultLauncher: " + isDefaultLauncher);

        if (isDefaultLauncher) {
            if (!interstitialGate.tryAcquire()) return;
            AdManager.INSTANCE.showInterstitial(this, aBoolean -> {
                interstitialGate.release();
                finishAdNavigation(PostAdTarget.HOME);
                return Unit.INSTANCE;
            });
        } else {
            showHomeLauncherChooser();
        }
        overridePendingTransition(R.anim.a_fade_in, R.anim.a_fade_out);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        SettingsMenuAction action = SettingsMenuResolver.resolve(item.getItemId(), viewpager.getCurrentItem());
        if (menuDispatcher.dispatch(action)) {
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private final InFlightGate interstitialGate = new InFlightGate();

    private final PostAdNavigation.Listener postAdListener = this::navigateAfterAd;

    private void finishAdNavigation(PostAdTarget target) {
        if (isFinishing()) return;
        if (ActivityKt.isGone(this)) {
            PostAdNavigation.INSTANCE.dispatch(target);
        } else {
            navigateAfterAd(target);
        }
    }

    private void navigateAfterAd(PostAdTarget target) {
        if (ActivityKt.isGone(this)) return;
        if (target == PostAdTarget.HOME) {
            startActivity(SettingsIntentHelper.createHomeLauncherIntent());
            finish();
        } else {
            startActivity(SettingsIntentHelper.createAboutIntent(ActSettings.this));
            overridePendingTransition(R.anim.a_slide_in_left, R.anim.a_slide_out_right);
        }
    }

    private final SafeClickListener aboutAdGate = new SafeClickListener(SafeClickListenerKt.AD_ACTION_CLICK_INTERVAL_MS, view -> {
        if (!interstitialGate.tryAcquire()) return Unit.INSTANCE;
        AdManager.INSTANCE.showInterstitial(this, aBoolean -> {
            interstitialGate.release();
            finishAdNavigation(PostAdTarget.ABOUT);
            return Unit.INSTANCE;
        });
        return Unit.INSTANCE;
    });

    @Override
    public void openAbout() {
        aboutAdGate.onClick(getWindow().getDecorView());
    }

    @Override
    public void resetTabDefaults(int currentTab) {
        if (utilSettings == null || toolbar == null) return;
        List<ResetEntry> entries;
        switch (currentTab) {
            case 0:
                if (lensInterface == null) return;
                entries = lensInterface.resetEntries();
                break;
            case 1:
                if (appsInterface == null) return;
                entries = appsInterface.resetEntries();
                break;
            case 2:
                if (settingsInterface == null) return;
                entries = settingsInterface.resetEntries();
                break;
            default:
                return;
        }
        if (entries.isEmpty()) return;
        if (resetFlow == null) resetFlow = new ResetFlow(new ResetStore(this, utilSettings));
        ResetPlan plan = resetFlow.prepare(entries);
        if (plan == null) {
            Snackbar.make(toolbar, R.string.reset_already_default, Snackbar.LENGTH_SHORT).show();
            return;
        }
        showResetPreview(currentTab, entries, plan);
    }

    private void showResetPreview(int tab, List<ResetEntry> entries, ResetPlan plan) {
        String[] backgroundNames = getResources().getStringArray(R.array.backgrounds);
        com.mckimquyen.ui.settings.ResetValueLabels labels = new com.mckimquyen.ui.settings.ResetValueLabels(
                intensity -> getString(intensity == com.mckimquyen.util.HapticIntensity.LIGHT ? R.string.haptic_intensity_light
                        : intensity == com.mckimquyen.util.HapticIntensity.MEDIUM ? R.string.haptic_intensity_medium
                        : R.string.haptic_intensity_strong),
                sortType -> getString(sortType.getDisplayNameResId()),
                mode -> mode.ordinal() < backgroundNames.length ? backgroundNames[mode.ordinal()] : mode.name(),
                nightMode -> UtilNightModeUtil.getNightModeDisplayName(getResources(), nightMode));
        ResetValueFormatter formatter = new ResetValueFormatter(
                getString(R.string.reset_value_on), getString(R.string.reset_value_off),
                getString(R.string.setting_search_hint_default), value -> getString(R.string.unit_ms_format, value),
                labels::labelFor);
        StringBuilder message = new StringBuilder();
        for (com.mckimquyen.ui.settings.ResetPreviewRow row : plan.getRows()) {
            if (message.length() > 0) message.append('\n');
            message.append(getString(R.string.reset_preview_row_format,
                    getString(row.getLabelRes()),
                    formatter.format(row.getKey(), row.getCurrentValue()),
                    formatter.format(row.getKey(), row.getDefaultValue())));
        }
        resetPreviewDialog = new MaterialAlertDialogBuilder(this, R.style.MaterialYouDialogTheme)
                .setTitle(R.string.reset_preview_title)
                .setMessage(message.toString())
                .setPositiveButton(R.string.reset_preview_confirm, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        AlertDialog dialog = resetPreviewDialog;
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            dialog.dismiss();
            resetPreviewDialog = null;
            resetFlow.confirm(plan, entries);
            refreshResetTab(tab);
            showResetUndo();
        }));
        dialog.setOnDismissListener(ignored -> {
            if (resetPreviewDialog == dialog) resetPreviewDialog = null;
        });
        dialog.show();
    }

    private void refreshResetTab(int tab) {
        switch (tab) {
            case 0:
                if (lensInterface != null) lensInterface.onResetStateChanged();
                break;
            case 1:
                if (appsInterface != null) appsInterface.onResetStateChanged();
                break;
            case 2:
                if (settingsInterface != null) settingsInterface.onResetStateChanged();
                break;
            default:
                break;
        }
    }

    private void showResetUndo() {
        Snackbar.make(toolbar, getString(R.string.snackbar_reset_successful), Snackbar.LENGTH_LONG)
                .setAction(R.string.reset_undo, view -> {
                    if (resetFlow == null || !resetFlow.undo()) {
                        Toast.makeText(this, R.string.reset_undo_failed, Toast.LENGTH_LONG).show();
                        return;
                    }
                    refreshResetTab(viewpager.getCurrentItem());
                })
                .show();
    }

    @Override
    public void rateApp() {
        com.mckimquyen.ext.ActivityKt.rateApp(this, this.getPackageName());
    }

    @Override
    public void openMoreApps() {
        com.mckimquyen.ext.ActivityKt.moreApp(this, "SAIGON PHANTOM LABS");
    }

    @Override
    public void shareApp() {
        com.mckimquyen.ext.ActivityKt.shareApp(this);
    }

    @Override
    public void openFacebookFanPage() {
        com.mckimquyen.ext.ActivityKt.likeFacebookFanpage(this);
    }

    @Override
    public void openWebUrl(@NonNull String url, int titleResId, boolean isExternal) {
        // The 4th parameter of openUrlInBrowser is isUsingInternalWebView, the opposite of isExternal, and it was passed straight through: GitHub, License
        // and Changelog (isExternal=true) went to SuperWebViewActivity, whose host allowlist is loitp.notion.site only, so it closed at once and nothing
        // opened. Every menu URL is opened in the user's browser (the Privacy item already was).
        openUrlInBrowser(this, url, getString(titleResId), false);
    }

    @Override
    public void sendFeedback() {
        sendEmail();
    }

    /**
     * AppsUpdatedReceiver chỉ được đăng ký động theo action package, không có trong manifest;
     * broadcast tường minh tới nó không bao giờ được giao. Phát thẳng qua AppEventManager.
     */
    private void sendUpdateAppsBroadcast() {
        com.mckimquyen.services.AppEventManager.INSTANCE.notifyAppsUpdated(null);
    }

    private void sendEditAppsBroadcast() {
        Intent editAppsIntent = new Intent(ActSettings.this, BroadcastReceivers.AppsEditedReceiver.class);
        sendBroadcast(editAppsIntent);
    }

    private void sendBackgroundChangedBroadcast() {
        Intent changeBackgroundIntent = new Intent(ActSettings.this,
                BroadcastReceivers.BackgroundChangedReceiver.class);
        sendBroadcast(changeBackgroundIntent);
    }

    public void sendNightModeBroadcast() {
        Intent nightModeIntent = new Intent(ActSettings.this, BroadcastReceivers.NightModeReceiver.class);
        sendBroadcast(nightModeIntent);
    }

    private void showSortTypeDialog() {
        if (utilSettings == null) return;
        dialogCoordinator.showSortTypeDialog(this, utilSettings, sortType -> {
            sendEditAppsBroadcast();
            return Unit.INSTANCE;
        });
        dlgSortType = dialogCoordinator.getDlgSortType();
    }

    public void showIconPackDialog() {
        if (utilSettings == null) return;
        dialogCoordinator.showIconPackDialog(this, utilSettings, packValue -> {
            if (settingsInterface != null) {
                settingsInterface.onValuesUpdated();
            }
            sendUpdateAppsBroadcast();
            return Unit.INSTANCE;
        });
        dlgIconPack = dialogCoordinator.getDlgIconPack();
    }

    public void showHomeLauncherChooser() {
        if (settingsInterface != null) {
            settingsInterface.onHomeLauncherChooserStarted();
        }
        UtilLauncher.resetPreferredLauncherAndOpenChooser(getApplicationContext());
    }

    /** FEAT-006: SAF-only, no raw filesystem path, works under scoped storage on every API level. */
    public void exportLayout() {
        SettingsIntentHelper.launchPickerSafely(
                () -> exportLayoutLauncher.launch(LAYOUT_EXPORT_FILE_NAME),
                () -> Toast.makeText(this, R.string.layout_export_failed, Toast.LENGTH_SHORT).show()
        );
    }

    public void importLayout() {
        SettingsIntentHelper.launchPickerSafely(
                () -> importLayoutLauncher.launch(new String[]{LAYOUT_MIME_TYPE}),
                () -> Toast.makeText(this, R.string.lens_optical_read_failed, Toast.LENGTH_SHORT).show()
        );
    }

    private void onLayoutExportUriPicked(Uri uri) {
        LayoutBackupIo.exportAsync(this, uri, success -> {
            Toast.makeText(
                    this,
                    success ? R.string.layout_export_success : R.string.layout_export_failed,
                    Toast.LENGTH_SHORT
            ).show();
            return Unit.INSTANCE;
        });
    }

    private void onLayoutImportUriPicked(Uri uri) {
        LayoutBackupIo.importAsync(this, uri, result -> {
            if (isFinishing() || isDestroyed()) return Unit.INSTANCE;
            if (result instanceof LayoutBackupParseResult.Malformed) {
                Toast.makeText(this, R.string.layout_import_failed_malformed, Toast.LENGTH_SHORT).show();
            } else if (result instanceof LayoutBackupParseResult.UnsupportedSchemaVersion) {
                Toast.makeText(this, R.string.layout_import_failed_unsupported_version, Toast.LENGTH_SHORT).show();
            } else if (result instanceof LayoutBackupParseResult.Success successResult) {
                showLayoutImportPreview(successResult.getBackup());
            }
            return Unit.INSTANCE;
        });
    }

    @androidx.annotation.VisibleForTesting
    void showLayoutImportPreview(LayoutBackup backup) {
        if (backup.getSchemaVersion() == LayoutBackup.SCHEMA_VERSION_V1) {
            showLegacyLayoutImportPreview(backup);
            return;
        }
        LayoutImportApplier.WorkspacePlan plan = LayoutImportApplier.INSTANCE.planV2(backup);
        LayoutImportApplier.PreviewCounts counts = LayoutImportApplier.INSTANCE.previewCounts(plan);
        String message = getString(R.string.layout_import_workspace_preview_message,
                counts.getLensCount(), counts.getTotalEntryCount());
        showImportConfirmDialog(message, backup);
    }

    private void showLegacyLayoutImportPreview(LayoutBackup backup) {
        LayoutBackupIo.previewLegacyAsync(this, backup, plan -> {
            if (isFinishing() || isDestroyed()) return Unit.INSTANCE;
            if (plan == null) {
                Toast.makeText(this, R.string.layout_import_workspace_failed, Toast.LENGTH_SHORT).show();
            } else if (plan.getMatched().isEmpty()) {
                Toast.makeText(this, R.string.layout_import_nothing_to_import, Toast.LENGTH_SHORT).show();
            } else {
                String message = getString(R.string.layout_import_preview_message, plan.getMatched().size(), plan.getSkippedCount())
                        + "\n" + getString(R.string.layout_import_v1_default_lens_note);
                showImportConfirmDialog(message, backup);
            }
            return Unit.INSTANCE;
        });
    }

    private void showImportConfirmDialog(String message, LayoutBackup backup) {
        layoutImportDialog = new MaterialAlertDialogBuilder(this, R.style.MaterialYouDialogTheme)
                .setTitle(R.string.layout_import_preview_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        AlertDialog previewDialog = layoutImportDialog;
        previewDialog.setOnShowListener(dialog -> previewDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    layoutImportDialog = null;
                    previewDialog.dismiss();
                    confirmImportAccess(backup);
                }));
        previewDialog.setOnDismissListener(dialog -> {
            if (layoutImportDialog == previewDialog) layoutImportDialog = null;
        });
        previewDialog.show();
    }

    private void confirmImportAccess(LayoutBackup backup) {
        // Refused before the unlock prompt: unlocking would not make this file importable.
        if (LayoutBackupIo.leavesOnlyLockedLenses(this,
                backup.getLenses().stream().map(lens -> lens.getId()).collect(java.util.stream.Collectors.toList()))) {
            Toast.makeText(this, R.string.lens_lock_last_unlocked, Toast.LENGTH_LONG).show();
            return;
        }
        LayoutBackupIo.lockedImportLensIdsAsync(this, backup, (lockedIds, lockedNames) -> {
            if (isFinishing() || isDestroyed()) return Unit.INSTANCE;
            if (lockedIds == null) {
                Toast.makeText(this, R.string.layout_import_workspace_failed, Toast.LENGTH_SHORT).show();
            } else if (lockedIds.isEmpty()) {
                LayoutBackupIo.applyWorkspaceAsync(this, backup, this::onWorkspaceImportResult);
            } else {
                com.mckimquyen.util.LensUnlockAuthenticator authenticator = lensUnlockAuthenticatorForTest != null
                        ? lensUnlockAuthenticatorForTest : systemLensUnlockAuthenticator;
                authenticator.authenticate(this, lockedNames, result -> {
                    if (isFinishing() || isDestroyed()) return Unit.INSTANCE;
                    if (result == com.mckimquyen.util.LensUnlockResult.SUCCESS) {
                        LayoutBackupIo.applyWorkspaceAsync(this, backup, lockedIds, this::onWorkspaceImportResult);
                    } else if (result != com.mckimquyen.util.LensUnlockResult.CANCELLED) {
                        Toast.makeText(this, R.string.lens_locked_message, Toast.LENGTH_LONG).show();
                    }
                    return Unit.INSTANCE;
                });
            }
            return Unit.INSTANCE;
        });
    }

    private Unit onWorkspaceImportResult(WorkspaceBackupImportResult result) {
        if (isFinishing() || isDestroyed()) return Unit.INSTANCE;
        if (result instanceof WorkspaceBackupImportResult.Applied) {
            Toast.makeText(this, R.string.layout_import_success, Toast.LENGTH_SHORT).show();
        } else if (result instanceof WorkspaceBackupImportResult.Recovered) {
            Toast.makeText(this, R.string.layout_import_workspace_recovered, Toast.LENGTH_LONG).show();
        } else if (result instanceof WorkspaceBackupImportResult.RecoveryRequired) {
            Toast.makeText(this, R.string.layout_import_workspace_recovery_required, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, R.string.layout_import_workspace_failed, Toast.LENGTH_LONG).show();
        }
        return Unit.INSTANCE;
    }

    public void showNightModeChooser() {
        if (utilSettings == null) return;
        dialogCoordinator.showNightModeChooser(this, utilSettings, mode -> {
            sendNightModeBroadcast();
            if (settingsInterface != null) {
                settingsInterface.onValuesUpdated();
            }
            return Unit.INSTANCE;
        }, () -> {
            recreate();
            return Unit.INSTANCE;
        });
        dlgNightMode = dialogCoordinator.getDlgNightMode();
    }

    public void showBackgroundDialog() {
        if (utilSettings == null) return;
        dialogCoordinator.showBackgroundDialog(this, utilSettings, () -> {
            sendBackgroundChangedBroadcast();
            if (settingsInterface != null) {
                settingsInterface.onValuesUpdated();
            }
            showWallpaperPicker();
            return Unit.INSTANCE;
        }, () -> {
            showBackgroundColorDialog();
            return Unit.INSTANCE;
        });
        dlgBackground = dialogCoordinator.getDlgBackground();
    }

    public void showWallpaperPicker() {
        startActivity(SettingsIntentHelper.createWallpaperPickerChooserIntent(getString(R.string.select_wallpaper)));
    }

    public void showBackgroundColorDialog() {
        if (utilSettings == null) return;
        dialogCoordinator.showBackgroundColorDialog(this, utilSettings, selectedHex -> {
            sendBackgroundChangedBroadcast();
            if (settingsInterface != null) {
                settingsInterface.onValuesUpdated();
            }
            return Unit.INSTANCE;
        });
    }

    public void showHighlightColorDialog() {
        if (utilSettings == null) return;
        dialogCoordinator.showHighlightColorDialog(this, utilSettings, selectedHex -> {
            if (settingsInterface != null) {
                settingsInterface.onValuesUpdated();
            }
            return Unit.INSTANCE;
        });
        dlgHighlightColor = dialogCoordinator.getDlgHighlightColor();
    }

    private void dismissAllDialogs() {
        dialogCoordinator.dismissAllDialogs();
        dlgSortType = null;
        dlgIconPack = null;
        dlgNightMode = null;
        dlgBackground = null;
        dlgHighlightColor = null;
        dlgTerms = null;
        if (resetPreviewDialog != null) {
            if (resetPreviewDialog.isShowing()) resetPreviewDialog.dismiss();
            resetPreviewDialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        try {
            dismissAllDialogs();
            if (layoutImportDialog != null) {
                if (layoutImportDialog.isShowing()) layoutImportDialog.dismiss();
                layoutImportDialog = null;
            }
            if (tabLayoutMediator != null) {
                tabLayoutMediator.detach();
                tabLayoutMediator = null;
            }
            if (viewpager != null) {
                if (pageChangeCallback != null) {
                    viewpager.unregisterOnPageChangeCallback(pageChangeCallback);
                    pageChangeCallback = null;
                }
                viewpager.setAdapter(null);
            }
            lensInterface = null;
            appsInterface = null;
            settingsInterface = null;
            if (resetFlow != null) resetFlow.clear();
            resetFlow = null;
        } finally {
            adVipDelegate.onDestroy();
            adView = null;
            super.onDestroy();
        }
    }

    /**
     * Fix 4.6: Static inner class for ViewPager2 callback to avoid memory leak
     */
    private static class PageChangeCallback extends ViewPager2.OnPageChangeCallback {
        private final java.lang.ref.WeakReference<FloatingActionButton> fabSortRef;

        PageChangeCallback(FloatingActionButton fabSort) {
            this.fabSortRef = new java.lang.ref.WeakReference<>(fabSort);
        }

        @Override
        public void onPageSelected(int position) {
            FloatingActionButton fabSort = fabSortRef.get();
            if (fabSort != null) {
                if (position == 1) {
                    fabSort.show();
                } else {
                    fabSort.hide();
                }
            }
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.a_fade_in, R.anim.a_fade_out);
    }

    private void sendEmail() {
        // Feedback used to do nothing at all when no email app existed (a println nobody sees); say so, with the "app not found" message every locale already has.
        if (!SettingsIntentHelper.startIfResolvable(this, SettingsIntentHelper.createFeedbackEmailIntent())) {
            Toast.makeText(this, R.string.error_app_not_found, Toast.LENGTH_SHORT).show();
        }
    }

    // No launch ad: the SDK would show it even after the user had left for the home screen, which Play forbids.
    // ponytail: turn it back on once AdmobApplovinWrapper checks that the screen is still resumed.
    private void checkShowAd() {
        if (flAdOpenApp != null) flAdOpenApp.setVisibility(View.GONE);
        boolean isNet = SettingsAdVipDelegate.isNetworkConnected(this);
        adVipDelegate.checkShowAd(this, flAdOpenApp, findViewById(R.id.bannerContainer), findViewById(R.id.tvLabelAd), isNet, AdSdkInitializer.isStarted(), false);
    }
}
