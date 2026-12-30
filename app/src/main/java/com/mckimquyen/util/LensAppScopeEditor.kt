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

    fun add(lensId: String?, ids: Set<String>, allIds: Set<String>): LensAppScope =
        apply(lensId, effectiveIds(lensId, allIds) + ids)

    fun remove(lensId: String?, ids: Set<String>, allIds: Set<String>): LensAppScope =
        apply(lensId, effectiveIds(lensId, allIds) - ids)

    /**
     * The result of a checklist that listed only [shownIds]: an app it did not list keeps its place in the lens, and a lens that shows
     * everything stays that way while nothing is unticked, so apps installed later still appear.
     */
    fun applyShown(lensId: String?, shownIds: Set<String>, picked: Set<String>, allIds: Set<String>): LensAppScope {
        val showsEverything = settings.getLensAppScope(lensId) == LensAppScope.ALL && picked.containsAll(shownIds)
        if (picked.isEmpty() || showsEverything) return apply(lensId, emptySet())
        return apply(lensId, effectiveIds(lensId, allIds) - shownIds + picked)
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
