package com.mckimquyen.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mckimquyen.R
import com.mckimquyen.adt.AppAdapter
import com.mckimquyen.adt.FragmentPagerAdapter
import com.mckimquyen.app.RAppsSingleton.Companion.instance
import com.mckimquyen.itf.AppsInterface
import com.mckimquyen.model.App
import com.mckimquyen.model.PinnedZone
import com.mckimquyen.services.AppEventManager
import com.mckimquyen.services.BroadcastReceivers.AppsEditedReceiver
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.mckimquyen.util.UtilApp
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.LensAppScopeEditor
import com.mckimquyen.ui.settings.ResetApplier
import com.mckimquyen.ui.settings.ResetEntries
import com.mckimquyen.ui.settings.ResetEntry
import com.mckimquyen.util.UtilSettings
import androidx.annotation.VisibleForTesting

class FrmApps : Fragment(), AppsInterface, AppAdapter.SelectionListener, ActionMode.Callback {

    companion object {
        fun newInstance() = FrmApps()
    }

    private var rvApps: RecyclerView? = null
    private var progressBarApps: CircularProgressIndicator? = null
    private var utilSettings: UtilSettings? = null
    private var appAdapter: AppAdapter? = null
    private var indexScrolledItem = 0
    private var actionMode: ActionMode? = null
    private var lensPickerDialog: androidx.appcompat.app.AlertDialog? = null

    /**
     * FEAT-007: `ActSettings` sets `viewpager.setOffscreenPageLimit(2)`, and with only 3
     * tabs total that keeps every page's Fragment fully RESUMED even off-screen — ViewPager2
     * does not pause non-current pages the way the old ViewPager did (confirmed live:
     * `onPause()` never fired on tab switch). Watching page selection directly is the
     * mechanism that actually fires when this tab loses focus.
     */
    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            if (position != FragmentPagerAdapter.TAB_APPS) {
                actionMode?.finish()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.frm_apps, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        utilSettings = UtilSettings(requireContext())
        setupViews(view)
        instance.apps?.let { setupRecycler(it) }
        // UI-024 fix: without this, an app-data change that happens while this tab is already
        // open and bound (a badge arriving, a sort/icon-pack change, anything RAppsSingleton
        // picks up) never reaches this screen until it's recreated - this tab had no live-data
        // observer of any kind before. ActHome's own Apps-tab-equivalent list (`homeAppAdapter`)
        // already does this via the same `appsEdited` event; this brings FrmApps in line with it
        // and with this story's own spec ("badge appears on both the fisheye grid icon and the
        // Apps tab row" - docs/superpowers/specs/2026-09-30-ui-024-notification-count-badges-design.md).
        AppEventManager.appsEdited.observe(viewLifecycleOwner) {
            instance.apps?.let { apps -> appAdapter?.updateApps(apps) }
        }
        AppEventManager.notificationBadgeSettingChanged.observe(viewLifecycleOwner) {
            // Setting changed, App data did not: force visible/all rows to rebind instead of
            // updateApps(), whose DiffUtil correctly reports no app-field change and emits none.
            // Lint's NotifyDataSetChanged suggestion doesn't apply - there is no per-item diff to
            // compute here, every bound row needs the same badge-visibility rebind.
            @Suppress("NotifyDataSetChanged")
            appAdapter?.notifyDataSetChanged()
        }
        requireActivity().findViewById<ViewPager2>(R.id.viewpager)?.registerOnPageChangeCallback(pageChangeCallback)
    }

    private fun setupViews(view: View) {
        rvApps = view.findViewById(R.id.rvApps)
        progressBarApps = view.findViewById(R.id.progressBarApps)

        // Initialize RecyclerView once
        rvApps?.apply {
            layoutManager = GridLayoutManager(requireContext(), resources.getInteger(R.integer.columns_apps))
            itemAnimator = DefaultItemAnimator()
            ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP or ItemTouchHelper.DOWN or
                    ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                0
            ) {
                override fun onMove(
                    recyclerView: RecyclerView,
                    source: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder
                ): Boolean = appAdapter?.moveItem(
                    source.bindingAdapterPosition,
                    target.bindingAdapterPosition,
                    false
                ) ?: false

                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

                override fun clearView(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder
                ) {
                    super.clearView(recyclerView, viewHolder)
                    appAdapter?.persistOrder()
                }

                // FEAT-007: long-press now enters multi-select (native ActionMode pattern).
                // ItemTouchHelper's own long-press-drag recognizer runs inside
                // RecyclerView.onInterceptTouchEvent — ahead of the row's OnLongClickListener —
                // so with this left `true` a real long-press was silently swallowed as a
                // (no-op, since it was released without moving) drag instead of ever reaching
                // the row's listener; confirmed live on-device, not just in adapter-level tests
                // that call toggleSelection() directly and never exercise touch dispatch at all.
                // Reordering still works without drag via the existing "Move earlier"/"Move
                // later" row-menu actions.
                override fun isLongPressDragEnabled(): Boolean = false
            }).attachToRecyclerView(this)
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        (context as? ActSettings)?.setAppsInterface(this)
    }

    private fun sendEditAppsBroadcast() {
        val editAppsIntent = Intent(requireContext(), AppsEditedReceiver::class.java)
        requireContext().sendBroadcast(editAppsIntent)
    }

    private fun setupRecycler(apps: ArrayList<App>?) {
        if (apps.isNullOrEmpty()) {
            progressBarApps?.isVisible = false
            return
        }

        // Save scroll position before updating
        (rvApps?.layoutManager as? LinearLayoutManager)?.let { lm ->
            indexScrolledItem = lm.findFirstCompletelyVisibleItemPosition()
        }

        progressBarApps?.isVisible = false
        rvApps?.isVisible = true

        // Reuse adapter if possible, otherwise create new one
        if (appAdapter == null) {
            appAdapter = AppAdapter(requireActivity(), apps)
            appAdapter?.setSelectionListener(this)
            rvApps?.adapter = appAdapter
        } else {
            appAdapter?.updateApps(apps)
        }

        rvApps?.scrollToPosition(indexScrolledItem)
        indexScrolledItem = 0
    }

    /** Writes this tab's defaults and refreshes what is on screen. */
    override fun onDefaultsReset() {
        utilSettings?.let { us -> ResetApplier.apply(us, ResetEntries.apps(us)) }
        onResetStateChanged()
    }

    override fun resetEntries(): List<ResetEntry> =
        utilSettings?.let { ResetEntries.apps(it) }.orEmpty()

    override fun onResetStateChanged() {
        if (context != null) sendEditAppsBroadcast()
    }

    override fun onAppsUpdated(apps: ArrayList<App>?) {
        setupRecycler(apps)
    }

    // ActSettings handles rotation itself, so the column count for the new width has to be read again here.
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        (rvApps?.layoutManager as? GridLayoutManager)?.spanCount = resources.getInteger(R.integer.columns_apps)
    }

    override fun onDestroyView() {
        // A live ActionMode outlives the view it was started for (it belongs to the host
        // Activity) — finish it here so it never survives pointing at a torn-down adapter.
        actionMode?.finish()
        activity?.findViewById<ViewPager2>(R.id.viewpager)?.unregisterOnPageChangeCallback(pageChangeCallback)
        rvApps?.adapter = null
        appAdapter = null
        rvApps = null
        progressBarApps = null
        lensPickerDialog?.dismiss()
        lensPickerDialog = null
        // UI-028: dismiss the bulk-uninstall confirmation so its window does not outlive the view.
        pendingUninstallDialog?.dismiss()
        pendingUninstallDialog = null
        utilSettings = null
        super.onDestroyView()
    }

    // ========================================================================
    // FEAT-007: MULTI-SELECT
    // ========================================================================

    override fun onSelectionChanged(selectedCount: Int) {
        if (selectedCount == 0) {
            actionMode?.finish()
            return
        }
        if (actionMode == null) {
            actionMode = (activity as? AppCompatActivity)?.startSupportActionMode(this)
        }
        actionMode?.title = resources.getQuantityString(R.plurals.apps_selected_count, selectedCount, selectedCount)
        actionMode?.invalidate()
    }

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        mode.menuInflater.inflate(R.menu.menu_apps_selection, menu)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
        val selected = appAdapter?.selectedApps.orEmpty()
        menu.findItem(R.id.menuItemBulkHide)?.isVisible = selected.any { it.isVisible }
        menu.findItem(R.id.menuItemBulkUnhide)?.isVisible = selected.any { !it.isVisible }
        return true
    }

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menuItemBulkSelectAll -> appAdapter?.selectAll()
            R.id.menuItemBulkHide -> {
                appAdapter?.bulkSetVisibility(false)
                mode.finish()
            }
            R.id.menuItemBulkUnhide -> {
                appAdapter?.bulkSetVisibility(true)
                mode.finish()
            }
            R.id.menuItemBulkPin -> {
                appAdapter?.bulkPin(PinnedZone.START)
                mode.finish()
            }
            R.id.menuItemBulkUninstall -> {
                confirmAndUninstallSelected()
                mode.finish()
            }
            R.id.menuItemBulkAddToLens, R.id.menuItemBulkRemoveFromLens -> {
                // Capture before finish(): onDestroyActionMode clears the adapter's selection.
                val ids = appAdapter?.selectedApps.orEmpty().map(LensAppScope::identifierOf).toSet()
                val add = item.itemId == R.id.menuItemBulkAddToLens
                mode.finish()
                pickLensThen { lensId -> applyBulkLensScope(lensId, ids, add) }
            }
            else -> return false
        }
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) {
        appAdapter?.clearSelection()
        actionMode = null
    }

    /** Test-only visibility: [FrmAppsSelectionIntegrationTest] reads this to assert the
     * confirmation dialog's real title/message/button state without Espresso (this project
     * has no working `onView()`/`check()` dependency chain yet — see
     * `SuperWebViewActivityWidgetTest`'s own disclosed note on the same gap; matches the
     * existing field-reflection pattern `ActSettingsDialogsIntegrationTest` already uses for
     * `ActSettings`'s own dialogs). */
    private var pendingUninstallDialog: androidx.appcompat.app.AlertDialog? = null

    /**
     * FEAT-007: `ACTION_UNINSTALL_PACKAGE` has no multi-package form — Android shows one
     * system confirmation per app. That's set as an explicit expectation in this dialog so
     * it isn't reported as a bug later. Packages are deduped since one package can own
     * several launcher components (Room stores per-component identity, uninstall is per-package).
     */
    private fun confirmAndUninstallSelected() {
        val packages = UtilApp.uninstallablePackages(appAdapter?.selectedApps.orEmpty().toList())
        val context = context ?: return
        if (packages.isEmpty()) {
            // Only work-profile rows were selected: they are skipped on purpose (see UtilApp.uninstallablePackages), so say why nothing happens.
            if (!appAdapter?.selectedApps.isNullOrEmpty()) {
                android.widget.Toast.makeText(context, R.string.bulk_uninstall_work_profile, android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        pendingUninstallDialog = MaterialAlertDialogBuilder(context, R.style.MaterialYouDialogTheme)
            .setTitle(R.string.bulk_uninstall_confirm_title)
            .setMessage(resources.getQuantityString(R.plurals.bulk_uninstall_confirm_message, packages.size, packages.size))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                packages.forEach { pkg ->
                    try {
                        startActivity(UtilApp.uninstallIntent(pkg))
                    } catch (_: Exception) {
                        // A single missing/invalid package must not stop the rest of the batch.
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
    /** One lens: no question asked. Several: a chooser, preselecting the lens being viewed. */
    private fun pickLensThen(onPicked: (String) -> Unit) {
        LensWorkspace.loadAll { lenses ->
            val ctx = context
            if (!isAdded || ctx == null || activity?.isFinishing != false || lenses.isEmpty()) return@loadAll
            if (lenses.size == 1) {
                onPicked(lenses.first().id)
                return@loadAll
            }
            val activeId = utilSettings?.getString(UtilSettings.KEY_ACTIVE_LENS_ID)
            val checked = lenses.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
            lensPickerDialog?.dismiss()
            lensPickerDialog = MaterialAlertDialogBuilder(ctx, R.style.MaterialYouDialogTheme)
                .setSingleChoiceItems(lenses.map { it.name }.toTypedArray(), checked) { dialog, which ->
                    onPicked(lenses[which].id)
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    @VisibleForTesting
    internal fun applyBulkLensScope(lensId: String, ids: Set<String>, add: Boolean) {
        val settings = utilSettings ?: return
        val allIds = RAppsSingleton.instance.apps.orEmpty().map(LensAppScope::identifierOf).toSet()
        val editor = LensAppScopeEditor(settings)
        if (add) editor.add(lensId, ids, allIds) else editor.remove(lensId, ids, allIds)
    }

}
