package com.mckimquyen.adt

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.mckimquyen.R
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.views.LensView

/**
 * FISH-008 Phase 2: pages a [ViewPager2][androidx.viewpager2.widget.ViewPager2] across lens
 * workspaces. A plain [RecyclerView.Adapter], not a `FragmentStateAdapter` - a lens page is one
 * custom [LensView], no child-fragment lifecycle is needed, so this avoids FragmentManager
 * transaction overhead entirely.
 *
 * Stable ids (from [LensWorkspace.id]) are the whole contract a dynamic item count needs here -
 * unlike `FragmentStateAdapter`, a plain adapter has no saved Fragment state to prune via
 * getItemId/containsItem, so [setHasStableIds] is sufficient for RecyclerView's own recycling to
 * follow lens create/delete/reorder correctly.
 */
class LensPagerAdapter(
    private val onBindPage: (LensView, LensWorkspace) -> Unit
) : RecyclerView.Adapter<LensPagerAdapter.PageHolder>() {

    private var lenses: List<LensWorkspace> = emptyList()
    private var lockedLensIds: Set<String> = emptySet()

    @android.annotation.SuppressLint("NotifyDataSetChanged") // Every page changes, the lens list does not.
    fun setLockedLensIds(ids: Set<String>) {
        if (lockedLensIds == ids) return
        lockedLensIds = ids.toSet()
        notifyDataSetChanged()
    }

    @androidx.annotation.VisibleForTesting
    fun lockedLensIdsForTest(): Set<String> = lockedLensIds

    init {
        setHasStableIds(true)
    }

    class PageHolder(pageRoot: android.view.View, val lensView: LensView) : RecyclerView.ViewHolder(pageRoot)

    // A counter per id, not hashCode: an imported backup may hold two distinct ids with equal hashes.
    private val itemIds = HashMap<String, Long>()

    override fun getItemId(position: Int): Long = itemIds.getOrPut(lenses[position].id) { itemIds.size.toLong() }

    override fun getItemCount(): Int = lenses.size

    fun lensAt(position: Int): LensWorkspace? = lenses.getOrNull(position)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
        val root = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_lens_page, parent, false)
        return PageHolder(root, root.findViewById(R.id.lensViews))
    }

    override fun onBindViewHolder(holder: PageHolder, position: Int) {
        val lens = lenses[position]
        val locked = lens.id in lockedLensIds
        val placeholder = holder.itemView.findViewById<android.widget.TextView>(R.id.tvLensLockedPlaceholder)
        if (locked) {
            holder.lensView.setApps(arrayListOf())
            holder.lensView.visibility = android.view.View.INVISIBLE
            placeholder.text = holder.itemView.context.getString(R.string.lens_locked_message)
            placeholder.visibility = android.view.View.VISIBLE
            holder.itemView.contentDescription = placeholder.text
            return
        }
        placeholder.visibility = android.view.View.GONE
        holder.lensView.visibility = android.view.View.VISIBLE
        holder.itemView.contentDescription = null
        onBindPage(holder.lensView, lens)
    }

    /**
     * A page the RecyclerView kept in its cache comes back WITHOUT another [onBindViewHolder], but LensView.onDetachedFromWindow has already released the
     * owner callbacks (search, edge swipe, lens menu, drag, curvature) that only the bind sets. With three lenses a swipe out and back left page 0 with none of
     * them. Reaching the owner again is the bind's job, so run it when the page is attached and one of those callbacks is missing; a first attach and a
     * freshly bound page already have them, and a locked page is never bound with a grid.
     */
    override fun onViewAttachedToWindow(holder: PageHolder) {
        super.onViewAttachedToWindow(holder)
        val position = holder.bindingAdapterPosition
        val lens = lenses.getOrNull(position) ?: return
        if (lens.id in lockedLensIds) return
        if (holder.lensView.hasOwnerCallbacks()) return
        onBindPage(holder.lensView, lens)
    }

    /** Diffs by id so an unrelated create/rename/delete doesn't reset scroll/page position. */
    fun submitLenses(newLenses: List<LensWorkspace>) {
        val old = lenses
        lenses = newLenses
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = newLenses.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) = old[oldPos].id == newLenses[newPos].id
            override fun areContentsTheSame(oldPos: Int, newPos: Int) = old[oldPos] == newLenses[newPos]
        }).dispatchUpdatesTo(this)
    }
}
