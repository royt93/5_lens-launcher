package com.mckimquyen.util

import com.mckimquyen.model.LayoutBackup
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * DB-009: puts a safety net under [WorkspaceBackupImportCoordinator].
 *
 * Right after the coordinator has snapshotted the current workspace, and before anything is replaced, the current
 * state is also written to [LocalWorkspaceBackups]. If the import then fails *and* the coordinator's own rollback
 * fails ([WorkspaceBackupImportResult.RecoveryRequired]), that checkpoint is applied instead.
 *
 * Only the checkpoint written by this very attempt is ever used: an older file on disk may describe a workspace the
 * user has since changed, so restoring it would silently lose newer work.
 */
class WorkspaceImportRecovery(
    private val store: WorkspaceBackupImportStore,
    private val backups: LocalWorkspaceBackups,
    private val currentStateJson: suspend () -> String
) {
    suspend fun apply(backup: LayoutBackup): WorkspaceBackupImportResult = recoveryMutex.withLock {
        var checkpoint: LayoutBackup? = null
        var checkpointFile: File? = null
        val guardedStore = object : WorkspaceBackupImportStore by store {
            override suspend fun snapshotDatabase(): Any {
                val snapshot = store.snapshotDatabase()
                checkpoint = writeCheckpoint { checkpointFile = it }
                return snapshot
            }

            // Both writes are in: a process killed during the screen refresh must not bring the old layout back.
            override fun replacePreferences(plan: LayoutImportApplier.WorkspacePlan) {
                store.replacePreferences(plan)
                backups.clearImportPending()
            }

            override suspend fun restoreDatabase(snapshot: Any) {
                checkpointFile?.let(backups::markImportPending)
                store.restoreDatabase(snapshot)
            }
        }

        val result = WorkspaceBackupImportCoordinator(guardedStore).apply(backup)
        val finalResult = if (result is WorkspaceBackupImportResult.RecoveryRequired) {
            checkpoint?.let { restore(it, result) } ?: result
        } else result
        // An exception (or process death) never reaches this line, so the marker stays and startup recovery can act on it.
        if (finalResult !is WorkspaceBackupImportResult.RecoveryRequired) backups.clearImportPending()
        finalResult
    }

    /** Writes the checkpoint and returns what was read back from disk, or null if it could not be made. */
    private suspend fun writeCheckpoint(onSaved: (File) -> Unit): LayoutBackup? = try {
        backups.save(currentStateJson())?.let { file ->
            onSaved(file)
            backups.markImportPending(file)
            backups.read(file)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Logger.e("WorkspaceImportRecovery: checkpoint failed, import continues without one", error)
        null
    }

    private suspend fun restore(
        saved: LayoutBackup,
        original: WorkspaceBackupImportResult.RecoveryRequired
    ): WorkspaceBackupImportResult = try {
        val plan = LayoutImportApplier.planV2(saved)
        store.restoreCheckpoint(plan)
        store.replacePreferences(plan)
        store.refreshWorkspace()
        WorkspaceBackupImportResult.Recovered(original.cause)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Logger.e("WorkspaceImportRecovery: restoring the checkpoint failed", error)
        original
    }

    companion object {
        /**
         * Startup counterpart: an import that died between the database and preference writes leaves its marker behind. Restores the
         * checkpoint that import took and clears the marker; returns true when it did. On failure the marker stays for the next start.
         */
        private val recoveryMutex = Mutex()

        suspend fun recoverPending(store: WorkspaceBackupImportStore, backups: LocalWorkspaceBackups): Boolean = recoveryMutex.withLock {
            val file = backups.pendingCheckpoint() ?: return@withLock false
            val saved = backups.read(file)
            if (saved == null) {
                backups.clearImportPending()
                return@withLock false
            }
            try {
                val plan = LayoutImportApplier.planV2(saved)
                store.restoreCheckpoint(plan)
                store.replacePreferences(plan)
                store.refreshWorkspace()
                backups.clearImportPending()
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Logger.e("WorkspaceImportRecovery: startup recovery failed", error)
                false
            }
        }
    }
}
