package nl.mpcjanssen.simpletask.usecase

import nl.mpcjanssen.simpletask.Query
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrderOpsTest {

    @Test
    fun manualSortsIsFileOrderKey() {
        assertEquals(
            listOf(Query.NORMAL_SORT + Query.SORT_SEPARATOR + Query.SORT_KEY_FILE_ORDER),
            OrderOps.manualSorts()
        )
    }

    @Test
    fun defaultSortListBuildsPrefixedKeys() {
        assertEquals(
            listOf("+!completed", "+!by_prio"),
            Query.defaultSortList(arrayOf("completed", "by_prio"))
        )
        assertEquals(emptyList<String>(), Query.defaultSortList(null))
    }

    @Test
    fun widgetFollowingMainListGetsManualSort() {
        val previous = Query.defaultSortList(arrayOf("by_prio", "completed"))
        val update = OrderOps.sortUpdateForWidget(previous, previous, OrderOps.manualSorts())
        assertEquals(OrderOps.manualSorts(), update)
    }

    @Test
    fun widgetWithCustomSortIsLeftAlone() {
        val previous = Query.defaultSortList(arrayOf("by_prio"))
        val custom = listOf(Query.REVERSED_SORT + Query.SORT_SEPARATOR + "by_due_date")
        assertNull(OrderOps.sortUpdateForWidget(custom, previous, OrderOps.manualSorts()))
    }

    @Test
    fun widgetFollowsMainListBackOnRestore() {
        val manual = OrderOps.manualSorts()
        val restored = Query.defaultSortList(arrayOf("by_prio", "completed"))
        val update = OrderOps.sortUpdateForWidget(manual, manual, restored)
        assertEquals(restored, update)
    }

    @Test
    fun reorderMovesVisibleTasksAndKeepsHiddenSlots() {
        val a = Any()
        val b = Any()
        val hidden1 = Any()
        val hidden2 = Any()
        val items = listOf(a, hidden1, b, hidden2)
        val reordered = OrderOps.reorderPreservingHidden(items, listOf(b, a))
        assertEquals(listOf(b, hidden1, a, hidden2), reordered)
    }

    @Test
    fun reorderKeepsOriginalOrderWhenVisibleUnchanged() {
        val a = Any()
        val b = Any()
        val hidden = Any()
        val items = listOf(a, b, hidden)
        assertEquals(items, OrderOps.reorderPreservingHidden(items, listOf(a, b)))
    }

    @Test
    fun reorderRejectsUnknownTasks() {
        val a = Any()
        val b = Any()
        val unknown = Any()
        assertNull(OrderOps.reorderPreservingHidden(listOf(a, b), listOf(a, unknown)))
    }

    @Test
    fun reorderMatchesDuplicatesByIdentity() {
        // Two structurally equal items must still be matched by identity.
        val dup1 = Box("same")
        val dup2 = Box("same")
        val other = Box("other")
        val items = listOf(dup1, dup2, other)
        // Only dup2 and other are visible; hidden dup1 keeps its slot.
        val reordered = OrderOps.reorderPreservingHidden(items, listOf(other, dup2)) ?: items
        assertEquals(listOf(dup1, other, dup2), reordered)
    }

    private class Box(val name: String)
}
