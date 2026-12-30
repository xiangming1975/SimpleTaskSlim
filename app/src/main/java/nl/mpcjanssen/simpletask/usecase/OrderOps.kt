package nl.mpcjanssen.simpletask.usecase

import nl.mpcjanssen.simpletask.Query

/**
 * Pure helpers for manual (drag) ordering decisions.
 *
 * Manual ordering is expressed as the single sort key "+!file_order" on the
 * main query. Widgets follow that change only when their own sort equals the
 * sort the main list had before the drag, so user-customised widget sorting
 * is never overwritten.
 */
object OrderOps {

    /** Sort key list that represents the manual, file-based order. */
    fun manualSorts(): ArrayList<String> = arrayListOf(
        Query.NORMAL_SORT + Query.SORT_SEPARATOR + Query.SORT_KEY_FILE_ORDER
    )

    /**
     * Sorts a widget should switch to after the main list's sort changed.
     *
     * @param widgetSorts the widget's current sort keys
     * @param mainSortsBefore the main list's sort keys before the change
     * @param mainSortsAfter the main list's new sort keys
     * @return the new sort keys when the widget followed the main list, null to keep the widget unchanged
     */
    fun sortUpdateForWidget(
        widgetSorts: List<String>,
        mainSortsBefore: List<String>,
        mainSortsAfter: List<String>
    ): List<String>? =
        if (widgetSorts == mainSortsBefore) ArrayList(mainSortsAfter) else null

    /**
     * Reorders [items] so the tasks in [visibleOrder] keep that relative order while
     * tasks not in [visibleOrder] (hidden/filtered rows) stay at their original slots.
     * Returns null when the reorder is impossible, i.e. the visible tasks are not a
     * subset of [items] (matched by identity).
     */
    fun <T> reorderPreservingHidden(
        items: List<T>,
        visibleOrder: List<T>
    ): List<T>? {
        val visibleSet = IdentityHashSet<T>()
        visibleOrder.forEach { visibleSet.add(it) }
        val positions = items.indices.filter { idx -> visibleSet.contains(items[idx]) }
        if (positions.size != visibleOrder.size) return null
        val reordered = items.toMutableList()
        for (i in visibleOrder.indices) {
            reordered[positions[i]] = visibleOrder[i]
        }
        return reordered
    }

    /** Minimal identity-based hash set (no java.util.IdentityHashMap dependency). */
    private class IdentityHashSet<T> {
        private val map = HashMap<Int, MutableList<T>>()
        fun add(item: T) {
            val bucket = map.getOrPut(System.identityHashCode(item)) { mutableListOf() }
            if (bucket.none { it === item }) bucket.add(item)
        }

        fun contains(item: T): Boolean {
            return map[System.identityHashCode(item)]?.any { it === item } == true
        }
    }
}
