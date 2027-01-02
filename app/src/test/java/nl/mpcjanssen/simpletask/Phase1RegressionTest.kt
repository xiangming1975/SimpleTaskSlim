package nl.mpcjanssen.simpletask

import nl.mpcjanssen.simpletask.task.Task
import nl.mpcjanssen.simpletask.util.addHeaderLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1RegressionTest {
    @Test
    fun queryClearResetsAllFilterState() {
        val query = Query()
        query.hideCompleted = true
        query.hideFuture = true
        query.hideHidden = false
        query.createIsThreshold = true
        query.contextsNot = true
        query.projectsNot = true
        query.prioritiesNot = true
        query.setSort(ArrayList(listOf("+!by_due_date")))

        query.clear()

        assertFalse(query.hideCompleted)
        assertFalse(query.hideFuture)
        assertTrue(query.hideHidden)
        assertFalse(query.createIsThreshold)
        assertFalse(query.contextsNot)
        assertFalse(query.projectsNot)
        assertFalse(query.prioritiesNot)
        assertTrue(query.toString().isEmpty())
        assertFalse(query.hasFilter())
    }

    @Test
    fun excludeListsMakeQueryActiveAndClear() {
        val query = Query()
        query.contextsExclude.add("home")
        query.projectsExclude.add("work")
        assertTrue(query.hasFilter())

        query.clear()
        assertTrue(query.contextsExclude.isEmpty())
        assertTrue(query.projectsExclude.isEmpty())
        assertFalse(query.hasFilter())
    }

    @Test
    fun hideFlagsMakeQueryActive() {
        val query = Query()
        query.hideFuture = true
        assertTrue(query.hasFilter())
        query.clear()
        query.hideHidden = false
        assertTrue(query.hasFilter())
    }

    @Test
    fun taskIdIsStableAcrossParsesAndPrefersUuid() {
        val first = Task("Buy milk +work")
        val second = Task("Buy milk +work")
        assertEquals(first.id, second.id)

        val uuid = "123e4567-e89b-12d3-a456-426614174000"
        val explicitUuid = Task("uuid:$uuid test")
        assertEquals(uuid, explicitUuid.uuid)
        assertEquals(uuid, explicitUuid.id)
        assertEquals(explicitUuid.id, Task("uuid:$uuid test").id)
    }

    @Test
    fun singleFutureSortDoesNotCrashHeaderGeneration() {
        val tasks = ArrayList<Task>()
        tasks.add(Task("task"))
        val headers = addHeaderLines(
            tasks,
            ArrayList(listOf("in_future")),
            "none",
            false
        )
        assertEquals(1, headers.size)
    }
}
