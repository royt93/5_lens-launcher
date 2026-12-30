package com.mckimquyen.util

import com.mckimquyen.services.AppEventManager
import com.mckimquyen.ui.settings.ResetSnapshot

/** FISH-038: writes a lens-to-lens move through [UtilSettings] and gives back what undo needs. */
class LensMoveApplier(private val settings: UtilSettings) {
    class Result(internal val appId: String, internal val lensIds: List<String>, internal val before: ResetSnapshot, internal val after: ResetSnapshot)

    /** Writes the move and returns what [undo] needs, or null when nothing was changed. */
    fun move(appId: String, sourceLensId: String, targetLensId: String): Result? {
        if (sourceLensId == targetLensId) return null
        val (newSource, newTarget) = LensMovePlan.plan(appId, stateOf(sourceLensId), stateOf(targetLensId)) ?: return null
        val keys = keysOf(sourceLensId) + keysOf(targetLensId)
        val before = settings.snapshotKeys(keys)
        write(sourceLensId, newSource)
        write(targetLensId, newTarget)
        AppEventManager.notifyLensScopeChanged(sourceLensId)
        AppEventManager.notifyLensScopeChanged(targetLensId)
        return Result(appId, listOf(sourceLensId, targetLensId), before, settings.snapshotKeys(keys))
    }

    /** Takes back only this move; false (nothing refreshed) when the write failed. A key edited since the move keeps that edit. */
    fun undo(move: Result): Boolean {
        val now = settings.snapshotKeys(move.before.values.keys).values
        val next = now.mapValuesTo(HashMap()) { (key, current) ->
            val old = move.before.values[key]
            when {
                current == move.after.values[key] -> old
                current is Set<*> -> if ((old as? Set<*>)?.contains(move.appId) == true) current + move.appId else current - move.appId
                else -> current
            }
        }
        move.lensIds.forEach { lensId ->
            val scopeKey = settings.lensKey(UtilSettings.KEY_LENS_APP_SCOPE, lensId)
            val selection = next[settings.lensKey(UtilSettings.KEY_LENS_APP_SELECTION, lensId)] as? Set<*>
            // Same safeguard as LensAppScopeEditor.apply: an empty selection means "show everything".
            if (next[scopeKey] == LensAppScope.SELECTED.name && selection.isNullOrEmpty()) next[scopeKey] = LensAppScope.ALL.name
        }
        val restored = settings.restoreKeys(ResetSnapshot(next))
        if (restored) AppEventManager.notifyLensScopeChanged(null)
        return restored
    }

    private fun stateOf(lensId: String) = LensState(
        settings.getLensAppScope(lensId), settings.getLensAppSelection(lensId), settings.getLensHiddenAppIds(lensId)
    )

    private fun write(lensId: String, state: LensState) {
        // Write the plan's scope as is: LensAppScopeEditor.apply would infer SELECTED from a stale selection on an
        // ALL target. The empty -> ALL safeguard already lives in LensMovePlan, so a blank lens cannot happen here.
        settings.saveLensAppScope(lensId, state.scope)
        settings.saveLensAppSelection(lensId, state.selection)
        settings.saveLensHiddenAppIds(lensId, state.hidden)
    }

    private fun keysOf(lensId: String): Set<String> = setOf(
        settings.lensKey(UtilSettings.KEY_LENS_APP_SCOPE, lensId),
        settings.lensKey(UtilSettings.KEY_LENS_APP_SELECTION, lensId),
        settings.lensKey(UtilSettings.KEY_LENS_HIDDEN_APP_IDS, lensId)
    )
}
