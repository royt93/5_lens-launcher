package com.mckimquyen.model

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mckimquyen.util.LensGroupPolicy

/**
 * FISH-008: Data access object for managing Lens workspaces.
 */
@Dao
interface LensWorkspaceDao {

    @Query("SELECT * FROM LENS_WORKSPACE ORDER BY ORDER_INDEX ASC, CREATED_AT ASC")
    suspend fun getAll(): List<LensWorkspace>

    @Query("SELECT * FROM LENS_WORKSPACE WHERE ID = :id LIMIT 1")
    suspend fun findById(id: String): LensWorkspace?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(workspace: LensWorkspace): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(workspace: LensWorkspace): Long

    @Update
    suspend fun update(workspace: LensWorkspace)

    /**
     * Changes only the NAME of one lens. A rename must not write back the group and the order of the object the caller was holding: the home screen keeps its
     * lens list from onCreate, so that object can be older than a group assigned or a reorder done in lens management meanwhile.
     */
    @Query("UPDATE LENS_WORKSPACE SET NAME = :name WHERE ID = :id")
    suspend fun updateName(id: String, name: String): Int

    @Delete
    suspend fun delete(workspace: LensWorkspace)

    /**
     * Refuses to delete the final lens or the default lens (DB-003: backup export/import require
     * exactly one `default` lens, and startup would resurrect it empty anyway); deleting a
     * workspace and its layout rows is atomic.
     */
    @Transaction
    suspend fun deleteLensIfMoreThanOne(id: String): Boolean {
        if (id == LensWorkspace.DEFAULT_LENS_ID) return false
        val lenses = getAll()
        if (lenses.size <= 1) return false
        val lens = findById(id) ?: return false
        delete(lens)
        AppDatabase.getInstance().appPersistentDao().deleteForLens(id)
        return true
    }

    /**
     * DB-004: older builds created lenses with `orderIndex = count`, which collides after a middle
     * lens is deleted, and a colliding workspace exports a file the importer rejects. Renumbers to
     * 0..n-1 keeping the displayed order (orderIndex, then createdAt, then id as a stable tiebreak).
     * Rewrites only rows whose index actually changes, so a healthy workspace is untouched.
     */
    @Transaction
    suspend fun normalizeOrderIndices() {
        val ordered = getAll().sortedWith(compareBy<LensWorkspace> { it.orderIndex }.thenBy { it.createdAt }.thenBy { it.id })
        ordered.forEachIndexed { index, lens -> if (lens.orderIndex != index) update(lens.copy(orderIndex = index)) }
    }

    @Query("DELETE FROM LENS_WORKSPACE")
    suspend fun deleteAll(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(workspaces: List<LensWorkspace>)

    @Transaction
    suspend fun assignGroup(lensIds: Set<String>, groupName: String?) {
        require(lensIds.isNotEmpty()) { "At least one lens is required" }
        require(groupName == null || groupName.isNotBlank()) { "Group name must not be blank" }
        require(groupName == null || LensGroupPolicy.normalizeName(groupName) == groupName) {
            "Group name must already be normalized"
        }
        val lenses = lensIds.map { id ->
            findById(id) ?: throw IllegalArgumentException("Unknown lens ID: $id")
        }
        lenses.forEach { update(it.copy(groupName = groupName)) }
    }

    /** v2-only destructive replacement; v1 imports use the default-lens layout applier instead. */
    @Transaction
    suspend fun replaceWorkspace(
        workspaces: List<LensWorkspace>,
        importedRows: List<AppPersistent>,
        installedIdentifiers: Set<String>? = null,
        preserveExistingLayout: Boolean = true
    ) {
        require(workspaces.isNotEmpty()) { "Workspace must contain at least the default lens" }
        require(workspaces.count { it.id == LensWorkspace.DEFAULT_LENS_ID } == 1) {
            "Workspace must contain exactly one default lens"
        }
        require(workspaces.map { it.id }.toSet().size == workspaces.size) { "Workspace contains duplicate lens IDs" }
        val lensIds = workspaces.map { it.id }.toSet()
        require(importedRows.all { it.lensId in lensIds })

        val appDao = AppDatabase.getInstance().appPersistentDao()
        val oldRows = appDao.getAllRows()
        val preservedByIdentifier = globalStatsByIdentifier(oldRows)
        val retainedLensFirst = compareBy<AppPersistent>({ it.lensId !in lensIds }, { it.lensId })
        val importedIds = importedRows.mapTo(mutableSetOf()) { it.identifier }
        val importedKeys = importedRows.mapTo(mutableSetOf()) { it.lensId to it.identifier }
        val restoredRows = (importedRows.map { imported ->
            val preserved = preservedByIdentifier[imported.identifier]
            imported.copy(
                id = null,
                openCount = preserved?.openCount ?: imported.openCount,
                paletteColor = preserved?.paletteColor ?: imported.paletteColor,
                notificationCount = preserved?.notificationCount ?: imported.notificationCount
            )
        } + oldRows
            .filter {
                (it.lensId to it.identifier) !in importedKeys &&
                    (it.identifier !in importedIds || (installedIdentifiers != null && it.identifier in installedIdentifiers))
            }
            .sortedWith(retainedLensFirst)
            .map { old ->
                // Owner decision 2026-11-28: an app that is still installed (installed after the backup was taken, or a work-profile app, which exports
                // never carry) keeps the row it had, in the lens it had; if the import removed that lens the row moves to the default lens, so no row is left
                // pointing at a lens that no longer exists. Only an app that is no longer installed is parked invisibly with its stats, as the v2 spec says.
                // null = the installed set is unknown, which must never hide anything.
                if (!preserveExistingLayout && AppIdentity.userIdOf(old.identifier) == AppIdentity.PRIMARY_USER_ID) {
                    old.copy(
                        id = null,
                        orderNumber = -1,
                        appVisible = true,
                        appOpened = true,
                        isFavorite = false,
                        folderName = null,
                        pinnedZone = PinnedZone.NONE.name,
                        lensId = old.lensId.takeIf { it in lensIds } ?: LensWorkspace.DEFAULT_LENS_ID
                    )
                } else if (!preserveExistingLayout || installedIdentifiers == null || old.identifier in installedIdentifiers) {
                    old.copy(id = null, lensId = old.lensId.takeIf { it in lensIds } ?: LensWorkspace.DEFAULT_LENS_ID)
                } else old.copy(
                    id = null,
                    orderNumber = -1,
                    appVisible = false,
                    appOpened = true,
                    isFavorite = false,
                    folderName = null,
                    pinnedZone = PinnedZone.NONE.name,
                    lensId = LensWorkspace.DEFAULT_LENS_ID
                )
            }
            // Remapped rows can collide on (lens, app); the sort above makes a row from a retained lens win over one from a removed lens.
            .filter { (it.lensId to it.identifier) !in importedKeys }
            .distinctBy { it.lensId to it.identifier })

        // A lock is device security state: a backup may add one but never lift one.
        val lockedNow = oldRows.filter { !it.appOpened }.mapTo(HashSet()) { it.identifier }
        appDao.replaceWorkspaceLayout(restoredRows.map { if (it.identifier in lockedNow) it.copy(appOpened = false) else it })
        deleteAll()
        insertAll(workspaces)
    }

    @Transaction
    suspend fun restoreWorkspaceExactly(workspaces: List<LensWorkspace>, rows: List<AppPersistent>) {
        AppDatabase.getInstance().appPersistentDao().replaceWorkspaceLayout(rows)
        deleteAll()
        insertAll(workspaces)
    }
}
