package com.mckimquyen.model

import androidx.annotation.Keep
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.withTransaction
import com.mckimquyen.app.ApplicationScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CreatedLens(val lens: LensWorkspace, val copiedAppCount: Int)

/**
 * FISH-008: Represents an independent Lens workspace (e.g. "Lens 1", "Work", "Personal").
 * Each workspace owns its own app organization layout (pinned zones, custom order, visibility,
 * favorites, folders) in [AppPersistent].
 */
@Keep
@Entity(tableName = "LENS_WORKSPACE")
data class LensWorkspace(
    @PrimaryKey
    @ColumnInfo(name = "ID")
    val id: String,
    @ColumnInfo(name = "NAME")
    val name: String,
    @ColumnInfo(name = "ORDER_INDEX", defaultValue = "0")
    val orderIndex: Int = 0,
    @ColumnInfo(name = "CREATED_AT", defaultValue = "0")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "GROUP_NAME")
    val groupName: String? = null
) {
    companion object {
        const val DEFAULT_LENS_ID = "default"
        const val DEFAULT_LENS_NAME = "Lens 1"

        fun createDefault(): LensWorkspace = LensWorkspace(
            id = DEFAULT_LENS_ID,
            name = DEFAULT_LENS_NAME,
            orderIndex = 0,
            createdAt = 0L
        )

        /**
         * FISH-008 Phase 2: a fresh install (never ran MIGRATION_10_11) starts with an empty
         * LENS_WORKSPACE table - seed the default lens once at startup so the home screen
         * always has at least one lens to page. Existing installs already have this row from
         * the migration; [insertIfAbsent]'s IGNORE conflict strategy makes this a no-op there.
         */
        @JvmStatic
        fun seedDefaultIfAbsent() {
            ApplicationScope.scope.launch(Dispatchers.IO) { seedDefaultIfAbsentNow() }
        }

        internal suspend fun seedDefaultIfAbsentNow() = AppPersistent.runGuarded {
            val dao = AppDatabase.getInstance().lensWorkspaceDao()
            dao.insertIfAbsent(createDefault())
            // DB-004: repair duplicate orderIndex left behind by older builds.
            dao.normalizeOrderIndices()
        }

        private fun dao() = AppDatabase.getInstance().lensWorkspaceDao()

        /** DB-003: the single rule the Delete menus use; the DAO enforces the same one. */
        @JvmStatic
        fun canDelete(lensId: String, lensCount: Int): Boolean =
            lensCount > 1 && lensId != DEFAULT_LENS_ID

        /** Java-callable (see [com.mckimquyen.ext.Biometric.toggleLockApp] for the same block-
         *  lambda-from-Java pattern already used elsewhere in this codebase). Delivers on main. */
        @JvmStatic
        fun loadAll(onLoaded: (List<LensWorkspace>) -> Unit) {
            ApplicationScope.scope.launch(Dispatchers.Main.immediate) { loadAllGuarded(onLoaded) }
        }

        /** Only the database read is guarded: a failure skips [onLoaded], while an error inside the callback stays visible. */
        internal suspend fun loadAllGuarded(onLoaded: (List<LensWorkspace>) -> Unit) {
            var lenses: List<LensWorkspace>? = null
            AppPersistent.runGuarded { lenses = withContext(Dispatchers.IO) { loadAllNow() } }
            lenses?.let(onLoaded)
        }

        /** Seeds the default lens when the table is empty: ActHome can read before the startup seed has run. */
        internal suspend fun loadAllNow(): List<LensWorkspace> =
            dao().getAll().ifEmpty {
                dao().insertIfAbsent(createDefault())
                dao().getAll()
            }

        /** Owner decision (FISH-008 Phase 2): a new lens starts as a copy of [copyFromLensId]'s
         *  layout, not empty. */
        @JvmStatic
        fun createLens(name: String, copyFromLensId: String, onDone: (List<LensWorkspace>, CreatedLens) -> Unit) {
            ApplicationScope.scope.launch(Dispatchers.Main.immediate) { createLensGuarded(name, copyFromLensId, onDone) }
        }

        /** A database failure is logged and [onDone] is skipped, so a failed lens change cannot end the process. */
        internal suspend fun createLensGuarded(
            name: String,
            copyFromLensId: String,
            onDone: (List<LensWorkspace>, CreatedLens) -> Unit
        ) = AppPersistent.runGuarded {
            val created = withContext(Dispatchers.IO) { createLensNow(name, copyFromLensId) }
            val lenses = withContext(Dispatchers.IO) { dao().getAll() }
            onDone(lenses, created)
        }

        /** The DB work of [createLens], split out so it can be tested without Main/Application scopes. */
        internal suspend fun createLensNow(name: String, copyFromLensId: String): CreatedLens {
            val existing = dao().getAll()
            val newLens = LensWorkspace(
                id = java.util.UUID.randomUUID().toString(),
                name = name,
                orderIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1,
                // FISH-022: a copy joins its source's group (spec: duplicate copies group).
                groupName = existing.firstOrNull { it.id == copyFromLensId }?.groupName
            )
            val database = AppDatabase.getInstance()
            // One transaction: a copy that fails must not leave a lens with none of the source layout.
            val copiedAppCount = database.withTransaction {
                dao().insertOrUpdate(newLens)
                database.appPersistentDao().duplicateLensLayout(copyFromLensId, newLens.id)
            }
            return CreatedLens(newLens, copiedAppCount)
        }

        @JvmStatic
        fun renameLens(lens: LensWorkspace, newName: String, onDone: (List<LensWorkspace>) -> Unit) {
            ApplicationScope.scope.launch(Dispatchers.Main.immediate) { renameLensGuarded(lens, newName, onDone) }
        }

        internal suspend fun renameLensGuarded(
            lens: LensWorkspace,
            newName: String,
            onDone: (List<LensWorkspace>) -> Unit
        ) = AppPersistent.runGuarded {
            withContext(Dispatchers.IO) { dao().updateName(lens.id, newName) }
            notifyLensesChanged(onDone)
        }

        /** No DB-level cascade exists between LENS_WORKSPACE and APP_PERSISTENT (see
         *  AppDatabase's MIGRATION_10_11) - both deletes are explicit. */
        @JvmStatic
        fun deleteLens(lensId: String, onDone: (List<LensWorkspace>) -> Unit) {
            ApplicationScope.scope.launch(Dispatchers.Main.immediate) { deleteLensGuarded(lensId, onDone) }
        }

        internal suspend fun deleteLensGuarded(lensId: String, onDone: (List<LensWorkspace>) -> Unit) =
            AppPersistent.runGuarded {
                withContext(Dispatchers.IO) { dao().deleteLensIfMoreThanOne(lensId) }
                notifyLensesChanged(onDone)
            }

        private suspend fun notifyLensesChanged(onDone: (List<LensWorkspace>) -> Unit) {
            val lenses = withContext(Dispatchers.IO) { dao().getAll() }
            onDone(lenses)
        }
    }
}
