package nl.mpcjanssen.simpletask.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckedTextView
import android.widget.TextView
import nl.mpcjanssen.simpletask.R

enum class FilterState {
    NONE, INCLUDE, EXCLUDE
}

/**
 * Quick-filter drawer adapter with a per-item tri-state:
 * none -> include -> exclude -> none.
 */
class FilterTriStateAdapter(
    private val inflater: LayoutInflater,
    contextHeader: String,
    contexts: List<String>,
    projectHeader: String,
    projects: List<String>,
    initialStates: Map<String, FilterState>
) : BaseAdapter() {
    private data class Row(
        val header: Boolean,
        val label: String,
        val item: String?
    )

    private val rows = ArrayList<Row>()
    private val states = HashMap<String, FilterState>()

    init {
        rows.add(Row(true, contextHeader, null))
        contexts.forEach { item ->
            rows.add(Row(false, item, item))
            states[item] = initialStates[item] ?: FilterState.NONE
        }
        rows.add(Row(true, projectHeader, null))
        projects.forEach { item ->
            rows.add(Row(false, item, item))
            states[item] = initialStates[item] ?: FilterState.NONE
        }
    }

    override fun getCount(): Int = rows.size

    override fun getItem(position: Int): String = rows[position].item ?: ""

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getItemViewType(position: Int): Int = if (rows[position].header) 0 else 1

    override fun getViewTypeCount(): Int = 2

    override fun areAllItemsEnabled(): Boolean = false

    override fun isEnabled(position: Int): Boolean = !rows[position].header

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = rows[position]
        if (row.header) {
            val view = convertView ?: inflater.inflate(
                R.layout.drawer_list_header_uppercase, parent, false
            )
            (view as TextView).text = row.label
            return view
        }
        val view = convertView ?: inflater.inflate(
            R.layout.drawer_list_item, parent, false
        )
        val tv = view as CheckedTextView
        val item = row.item ?: row.label
        val label = if (item.startsWith("@") || item.startsWith("+")) item.substring(1) else item
        val prefix = when (states[item] ?: FilterState.NONE) {
            FilterState.INCLUDE -> "✓ "
            FilterState.EXCLUDE -> "− "
            FilterState.NONE -> ""
        }
        tv.text = prefix + label
        tv.isChecked = states[item] == FilterState.INCLUDE
        return view
    }

    fun cycleState(position: Int): Pair<String, FilterState>? {
        val row = rows.getOrNull(position) ?: return null
        val item = row.item ?: return null
        val next = when (states[item] ?: FilterState.NONE) {
            FilterState.NONE -> FilterState.INCLUDE
            FilterState.INCLUDE -> FilterState.EXCLUDE
            FilterState.EXCLUDE -> FilterState.NONE
        }
        states[item] = next
        notifyDataSetChanged()
        return Pair(item, next)
    }
}
