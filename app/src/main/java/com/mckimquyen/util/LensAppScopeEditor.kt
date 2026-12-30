package com.mckimquyen.util

import com.mckimquyen.services.AppEventManager

/**
 * FISH-021: the single writer of a lens's app scope. The Apps tab, the lens-menu checklist and
 * the grid's "Remove from this lens" all go through here, so none of them can leave a lens
 * SELECTED with nothing in it (a blank home screen).
 */
class LensAppScopeEditor(private val settings: UtilSettings) {

    /** The apps the lens shows right now, given every installed app id. */
    fun effectiveIds(lensId: String?, allIds: Set<String>): Set<String> =
        when (settings.getLensAppScope(lensId)) {
            LensAppScope.ALL -> allIds
            LensAppScope.SELECTED -> settings.getLensAppSelection(lensId)
        }

    /** A lens left with every installed app keeps showing everything, so apps installed later appear too. */
    fun add(lensId: String?, ids: Set<String>, allIds: Set<String>): LensAppScope {
        val selection = effectiveIds(lensId, allIds) + ids
        return apply(lensId, if (selection.containsAll(allIds)) emptySet() else selection)
    }

    fun remove(lensId: String?, ids: Set<String>, allIds: Set<String>): LensAppScope =
        apply(lensId, effectiveIds(lensId, allIds) - ids)

    /**
     * The result of a checklist that listed only [shownIds]: an app it did not list keeps its place in the lens. Ticking every listed
     * app means "show everything", so a hidden app left out earlier returns too and apps installed later appear.
     */
    fun applyShown(lensId: String?, shownIds: Set<String>, picked: Set<String>, allIds: Set<String>): LensAppScope {
        // OK without a change edits nothing, even when every listed app happens to be ticked already.
        if (picked == effectiveIds(lensId, allIds).intersect(shownIds)) return settings.getLensAppScope(lensId)
        val everything = picked.isEmpty() || picked.containsAll(shownIds)
        return apply(lensId, if (everything) emptySet() else effectiveIds(lensId, allIds) - shownIds + picked)
    }

    /** Replaces the selection. An empty result means "show everything", never a blank lens. */
    fun apply(lensId: String?, ids: Set<String>): LensAppScope {
        val scope = if (ids.isEmpty()) LensAppScope.ALL else LensAppScope.SELECTED
        settings.saveLensAppSelection(lensId, ids)
        settings.saveLensAppScope(lensId, scope)
        AppEventManager.notifyLensScopeChanged(lensId)
        return scope
    }
}
