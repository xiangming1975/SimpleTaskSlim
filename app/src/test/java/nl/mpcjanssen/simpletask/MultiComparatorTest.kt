package nl.mpcjanssen.simpletask

import nl.mpcjanssen.simpletask.task.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiComparatorTest {

    private val today = "2026-12-30"

    private fun sorts(vararg keys: String) = ArrayList(keys.toList())

    @Test
    fun fileOrderKeepsListOrder() {
        val tasks = listOf(Task("2026-01-02 alpha"), Task("2026-01-01 beta"))
        val comp = MultiComparator(sorts("+!file_order"), today, false, false, null)
        val sorted = tasks.sortedWith(comp.comparator)
        assertEquals(tasks, sorted)
    }

    @Test
    fun fileOrderFlagFollowsDirection() {
        // The comparator itself is order-neutral for file_order; the reversal
        // is applied by TodoList.getSortedTasks via the fileOrder flag.
        val forward = MultiComparator(sorts("+!file_order"), today, false, false, null)
        val backward = MultiComparator(sorts("-!file_order"), today, false, false, null)
        assertTrue(forward.fileOrder)
        assertTrue(!backward.fileOrder)
    }

    @Test
    fun byPrioSortsPriorityAscending() {
        val tasks = listOf(Task("(C) c-task"), Task("(A) a-task"), Task("no-prio"))
        val comp = MultiComparator(sorts("+!by_prio"), today, false, false, null)
        val sorted = tasks.sortedWith(comp.comparator)
        assertEquals(listOf("(A) a-task", "(C) c-task", "no-prio"), sorted.map { it.text })
    }

    @Test
    fun alphabeticalIsCaseInsensitiveWhenConfigured() {
        val tasks = listOf(Task("Banana"), Task("apple"), Task("Cherry"))
        val comp = MultiComparator(sorts("+!alphabetical"), today, false, false, null)
        val sorted = tasks.sortedWith(comp.comparator)
        assertEquals(listOf("apple", "Banana", "Cherry"), sorted.map { it.text })
    }

    @Test
    fun byDueDatePutsMissingDatesLast() {
        val tasks = listOf(Task("no-date"), Task("due:2026-01-02 early"), Task("due:2026-01-01 first"))
        val comp = MultiComparator(sorts("+!by_due_date"), today, false, false, null)
        val sorted = tasks.sortedWith(comp.comparator)
        assertEquals(
            listOf("due:2026-01-01 first", "due:2026-01-02 early", "no-date"),
            sorted.map { it.text }
        )
    }

    @Test
    fun completedSortKeyFalseFirstForNormalDirection() {
        val tasks = listOf(Task("x done"), Task("y open"))
        val comp = MultiComparator(sorts("+!completed"), today, false, false, null)
        val sorted = tasks.sortedWith(comp.comparator)
        assertEquals("y open", sorted.first().text)
    }

    @Test
    fun inFutureUsesThresholdWhenCreateIsThreshold() {
        val future = Task("2027-01-01 future-dated")
        val past = Task("2020-01-01 past-dated")
        val tasks = listOf(future, past)
        val comp = MultiComparator(sorts("+!in_future"), today, false, true, null)
        val sorted = tasks.sortedWith(comp.comparator)
        // Past (not in future) sorts before future-dated tasks.
        assertEquals("2020-01-01 past-dated", sorted.first().text)
        assertTrue(sorted.last().inFuture(today, true))
    }
}
