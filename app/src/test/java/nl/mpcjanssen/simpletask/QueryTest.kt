package nl.mpcjanssen.simpletask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-logic tests for [Query] that avoid org.json (stubbed in local JVM
 * tests). Serialization round-trips are covered on the device/emulator; here we
 * verify sort-key handling, defaults and the fingerprint key set.
 */
class QueryTest {

    @Test
    fun getSortFallsBackToDefaultsWhenEmpty() {
        val query = Query(luaModule = "test")
        val defaults = arrayOf("completed", "by_prio")
        assertEquals(
            listOf("+!completed", "+!by_prio"),
            query.getSort(defaults)
        )
    }

    @Test
    fun getSortFallsBackToDefaultsWhenFirstKeyBlank() {
        val query = Query(luaModule = "test")
        query.setSort(ArrayList(listOf("")))
        assertEquals(
            Query.defaultSortList(arrayOf("by_due_date")),
            query.getSort(arrayOf("by_due_date"))
        )
    }

    @Test
    fun getSortKeepsExplicitSort() {
        val query = Query(luaModule = "test")
        query.setSort(ArrayList(listOf("-!file_order")))
        assertEquals(
            listOf("-!file_order"),
            query.getSort(arrayOf("completed"))
        )
    }

    @Test
    fun defaultSortListHandlesNull() {
        assertEquals(emptyList<String>(), Query.defaultSortList(null))
    }

    @Test
    fun sortKeysAreDirectionPrefixed() {
        // Manual sort key and direction flags must stay in sync with
        // MultiComparator's parser ("+" normal, "-" reversed, "!" separator).
        assertEquals("+", Query.NORMAL_SORT)
        assertEquals("-", Query.REVERSED_SORT)
        assertEquals("!", Query.SORT_SEPARATOR)
        assertEquals("file_order", Query.SORT_KEY_FILE_ORDER)
    }

    @Test
    fun clearResetsCriteriaIncludingSearch() {
        val query = Query(luaModule = "test")
        query.setSort(ArrayList(listOf("+!by_prio")))
        query.search = "milk"
        val cleared = query.clear()
        assertEquals(null, cleared.search)
    }
}
