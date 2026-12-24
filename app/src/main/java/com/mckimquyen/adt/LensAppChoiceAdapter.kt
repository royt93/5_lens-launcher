package com.mckimquyen.adt

import android.app.Application
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App

/** Icon và nhãn dùng chung một dòng checkable native; ListView giữ trạng thái chọn. */
class LensAppChoiceAdapter(context: Context, private val apps: List<App>) :
    ArrayAdapter<CharSequence>(context, android.R.layout.simple_list_item_multiple_choice, apps.map { it.label }) {

    internal var iconReloader = AppIconReloader()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = super.getView(position, convertView, parent) as CheckedTextView
        val app = apps[position]
        row.tag = app.iconCacheKey
        val bitmap = RAppsSingleton.instance.getAppIcon(app.iconCacheKey) ?: app.icon
        showIcon(row, bitmap?.toDrawable(context.resources)
            ?: requireNotNull(AppCompatResources.getDrawable(context, R.mipmap.ic_launcher)).mutate())
        row.compoundDrawablePadding = (ICON_GAP_DP * context.resources.displayMetrics.density).toInt()
        if (bitmap == null) reloadMissingIcon(row, app)
        return row
    }

    private fun showIcon(row: CheckedTextView, icon: Drawable) {
        val size = (ICON_SIZE_DP * context.resources.displayMetrics.density).toInt()
        icon.setBounds(0, 0, size, size)
        row.setCompoundDrawablesRelative(icon, null, null, null)
    }

    private fun reloadMissingIcon(row: CheckedTextView, app: App) {
        val application = context.applicationContext as? Application ?: return
        iconReloader.request(application, app) { loaded ->
            if (row.tag == app.iconCacheKey) showIcon(row, loaded.toDrawable(context.resources))
        }
    }

    companion object {
        const val ICON_SIZE_DP = 40
        private const val ICON_GAP_DP = 12
    }
}
