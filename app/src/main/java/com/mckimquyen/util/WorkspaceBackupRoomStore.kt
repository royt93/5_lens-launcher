package com.mckimquyen.util

import android.content.Context
import com.mckimquyen.app.RApplication
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.globalStatsByIdentifier
import com.mckimquyen.services.AppRefreshState
import com.mckimquyen.services.TaskUpdateApps

class WorkspaceBackupRoomSnapshot(val lenses: List<LensWorkspace>, val rows: List<AppPersistent>)

class WorkspaceBackupRoomStore(
    context: Context,
    private val refreshPipeline: TaskUpdateApps? = (context.applicationContext as? RApplication)?.appRefreshPipeline,
    private val authenticatedLensIds: Set<String> = emptySet(),
    private val installedLegacyIds: () -> Set<String> = {
        LayoutBackupIo.installedLegacyApps(context.applicationContext).mapTo(HashSet()) { it.identifier }
    }
) : WorkspaceBackupImportStore {
    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance()
    private val settings = UtilSettings(appContext)

    override suspend fun snapshotDatabase(): Any = WorkspaceBackupRoomSnapshot(
        database.lensWorkspaceDao().getAll(),
        database.appPersistentDao().getAllRows()
    )

    override fun snapshotPreferences(): Any = settings.snapshotWorkspacePreferences()

    override suspend fun validateImport(plan: LayoutImportApplier.WorkspacePlan) {
        val required = LayoutBackupIo.lockedImportLensIds(appContext, plan.schemaVersion)
        check(authenticatedLensIds.containsAll(required)) { "Locked lenses require authentication before import" }
        check(
            plan.schemaVersion == LayoutBackup.SCHEMA_VERSION_V1 ||
                !LayoutBackupIo.leavesOnlyLockedLenses(appContext, plan.lenses.map { it.id })
        ) { "An import must keep at least one lens unlocked" }
    }

    override suspend fun replaceDatabase(plan: LayoutImportApplier.WorkspacePlan) {
        validateImport(plan)
        replaceDatabase(plan, preserveExistingLayout = true)
    }

    override suspend fun restoreCheckpoint(plan: LayoutImportApplier.WorkspacePlan) = replaceDatabase(plan, preserveExistingLayout = false)

    private suspend fun replaceDatabase(plan: LayoutImportApplier.WorkspacePlan, preserveExistingLayout: Boolean) {
        require(plan.schemaVersion == LayoutBackup.CURRENT_SCHEMA_VERSION)
        database.lensWorkspaceDao().replaceWorkspace(
            plan.lenses.map { LensWorkspace(it.id, it.name, it.orderIndex, groupName = it.groupName) },
            plan.lenses.flatMap { lens ->
                lens.entries.map { entry ->
                    AppPersistent(
                        packageName = entry.packageName,
                        name = entry.name,
                        identifier = AppPersistent.generateIdentifier(entry.packageName, entry.name),
                        orderNumber = entry.orderNumber,
                        appVisible = entry.appVisible,
                        appOpened = entry.appOpened,
                        isFavorite = entry.isFavorite,
                        folderName = entry.folderName,
                        pinnedZone = entry.pinnedZone,
                        lensId = lens.id
                    )
                }
            },
            installedIdentifiers = installedIdentifiers(),
            preserveExistingLayout = preserveExistingLayout
        )
    }

    /**
     * The identities of the apps installed right now, taken from the in-memory snapshot (user-aware, so work-profile apps count). An empty snapshot means the
     * app list has not loaded yet; that is reported as "unknown" (null) and replaceWorkspace then hides nothing, instead of treating every app as uninstalled.
     */
    private fun installedIdentifiers(): Set<String>? {
        val apps = com.mckimquyen.app.RAppsSingleton.instance.apps.orEmpty()
        return if (apps.isEmpty()) null else apps.mapTo(HashSet()) { it.identifier }
    }

    override suspend fun applyLegacyV1(plan: LayoutImportApplier.WorkspacePlan) {
        require(plan.schemaVersion == LayoutBackup.SCHEMA_VERSION_V1)
        require(plan.lenses.size == 1) { "V1 backup must contain exactly one default lens" }
        require(plan.lenses.single().id == LensWorkspace.DEFAULT_LENS_ID) {
            "V1 backup must target the default lens"
        }
        validateImport(plan)
        val dao = database.appPersistentDao()
        val allRows = dao.getAllRows()
        val oldDefault = allRows.filter { it.lensId == LensWorkspace.DEFAULT_LENS_ID }
        val preservedByIdentifier = globalStatsByIdentifier(allRows)
        val installedIds = installedLegacyIds()
        val lockedNow = allRows.filter { !it.appOpened }.mapTo(HashSet()) { it.identifier }
        val installedEntries = plan.lenses.single().entries.filter { entry ->
            AppPersistent.generateIdentifier(entry.packageName, entry.name) in installedIds
        }
        val imported = installedEntries.map { entry ->
            AppPersistent(
                packageName = entry.packageName,
                name = entry.name,
                identifier = AppPersistent.generateIdentifier(entry.packageName, entry.name),
                orderNumber = entry.orderNumber,
                appVisible = entry.appVisible,
                appOpened = entry.appOpened &&
                    AppPersistent.generateIdentifier(entry.packageName, entry.name) !in lockedNow,
                isFavorite = entry.isFavorite,
                folderName = entry.folderName,
                pinnedZone = entry.pinnedZone,
                lensId = LensWorkspace.DEFAULT_LENS_ID
            )
        }
        val importedIds = imported.mapTo(mutableSetOf()) { it.identifier }
        val merged = imported.map { row ->
            val old = preservedByIdentifier[row.identifier]
            row.copy(
                openCount = old?.openCount ?: row.openCount,
                paletteColor = old?.paletteColor ?: row.paletteColor,
                notificationCount = old?.notificationCount ?: row.notificationCount
            )
        } + oldDefault.filter { it.identifier !in importedIds }
        dao.replaceDefaultLensLayout(merged)
    }

    override fun replacePreferences(plan: LayoutImportApplier.WorkspacePlan) {
        require(plan.schemaVersion == LayoutBackup.CURRENT_SCHEMA_VERSION)
        check(settings.replaceWorkspacePreferences(
            plan.lenses.map { it.toAppSettingsBackup() },
            plan.activeLensId,
            plan.collapsedGroupNames
        )) { "Unable to commit workspace preferences" }
    }

    override suspend fun restoreDatabase(snapshot: Any) {
        val previous = snapshot as WorkspaceBackupRoomSnapshot
        database.lensWorkspaceDao().restoreWorkspaceExactly(previous.lenses, previous.rows)
    }

    override fun restorePreferences(snapshot: Any): Boolean =
        settings.restoreWorkspacePreferences(snapshot as WorkspacePreferencesSnapshot)

    override suspend fun refreshWorkspace() {
        // appsEdited only re-sorts the list already in memory. An import rewrote Room (favourites, folders, pins, order, hidden, lens ids), so the snapshot
        // is rebuilt from it first; otherwise the next drag writes the pre-import state back over the imported one. Same merge the lens switch uses, over
        // the apps already in memory: no PackageManager scan, and the version bump makes a sorter that is running re-sort from the new list.
        // A scan already running read Room before the import and would commit that older state over this one. execute() starts a newer generation, which
        // discards it, so the scan restarts from the imported rows.
        val scanInFlight = refreshPipeline?.state?.value is AppRefreshState.Loading
        val shells = com.mckimquyen.app.RAppsSingleton.instance.apps.orEmpty()
        if (shells.isNotEmpty()) {
            val lensId = settings.getString(UtilSettings.KEY_ACTIVE_LENS_ID) ?: LensWorkspace.DEFAULT_LENS_ID
            com.mckimquyen.app.RAppsSingleton.instance.apps = UtilApp.mergeLensPersistence(shells, lensId, settings.sortType)
        }
        if (scanInFlight) refreshPipeline?.execute()
        com.mckimquyen.services.AppEventManager.notifyAppsEdited()
        com.mckimquyen.services.AppEventManager.notifyLensScopeChanged()
        LensShortcuts.refresh(appContext, database.lensWorkspaceDao().getAll())
    }
}
