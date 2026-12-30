package nl.mpcjanssen.simpletask

import android.view.View
import android.widget.AbsListView
import android.widget.AdapterView
import android.widget.AdapterView.OnItemLongClickListener
import android.widget.PopupMenu
import nl.mpcjanssen.simpletask.adapters.SavedFilterAdapter
import nl.mpcjanssen.simpletask.databinding.MainBinding

/**
 * Owns the saved-filter drawer (right side): list rendering, activation,
 * per-item menu (delete/shortcut/rename/update) and the empty-state hint.
 */
class SavedFilterDrawerController(
    private val activity: Simpletask,
    private val binding: MainBinding,
    private val onCloseDrawer: () -> Unit,
    private val onQuickFilterRefresh: () -> Unit
) {
    fun update() {
        val idQueryPairs =
            QueryStore.ids().mapTo(mutableListOf()) { Pair(it, QueryStore.get(it)) }
        val hasQueries = idQueryPairs.isNotEmpty()
        val queries = idQueryPairs.sortedBy { it.second.name }
        val activeFilter = TodoApplication.config.mainQuery
        val activeFingerprint = activeFilter.filterFingerprint()
        val names = if (hasQueries) {
            queries.map { entry ->
                if (entry.second.query.filterFingerprint() == activeFingerprint) {
                    "✓ ${entry.second.name}"
                } else {
                    entry.second.name
                }
            }
        } else {
            listOf(activity.getString(R.string.nav_drawer_hint))
        }

        if (hasQueries) {
            binding.navDrawer.adapter = SavedFilterAdapter(
                activity.layoutInflater, names
            ) { position, anchor ->
                showMenu(queries, position, anchor)
            }
            binding.navDrawer.choiceMode = AbsListView.CHOICE_MODE_NONE
            binding.navDrawer.isLongClickable = true
            binding.navDrawer.onItemClickListener =
                AdapterView.OnItemClickListener { _, _, position, _ ->
                    apply(queries, position)
                }
            binding.navDrawer.onItemLongClickListener =
                OnItemLongClickListener { _, view, position, _ ->
                    showMenu(queries, position, view)
                    true
                }
        } else {
            binding.navDrawer.adapter = android.widget.ArrayAdapter(
                activity, R.layout.drawer_list_item, names
            )
            // Do not keep click listeners from the last non-empty saved-filter list:
            // they capture an old `queries` list and would apply a deleted filter.
            binding.navDrawer.onItemClickListener = null
            binding.navDrawer.onItemLongClickListener = null
        }
    }

    private fun apply(queries: List<Pair<String, NamedQuery>>, position: Int) {
        queries.getOrNull(position)?.let {
            val query = it.second.query
            activity.intent = query.saveInIntentTrusted(activity.intent)
            TodoApplication.config.mainQuery = query
            activity.onSavedFilterApplied(query)
            onCloseDrawer()
            onQuickFilterRefresh()
        }
    }

    private fun showMenu(
        queries: List<Pair<String, NamedQuery>>,
        position: Int,
        anchor: View
    ) {
        val query = queries.getOrNull(position) ?: return
        val popupMenu = PopupMenu(activity, anchor)
        popupMenu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.menu_saved_filter_delete -> activity.deleteSavedQuery(query.first)
                R.id.menu_saved_filter_shortcut -> activity.createFilterShortcut(query.second)
                R.id.menu_saved_filter_rename -> activity.renameSavedQuery(query.first)
                R.id.menu_saved_filter_update -> activity.updateSavedQuery(
                    query.second, TodoApplication.config.mainQuery
                )
            }
            true
        }
        popupMenu.menuInflater.inflate(R.menu.saved_filter, popupMenu.menu)
        popupMenu.show()
    }
}
