package nl.mpcjanssen.simpletask.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StableIdsTest {
    @Test
    fun stableForSameId() {
        assertEquals(
            StableIds.stableIntId("123e4567-e89b-12d3-a456-426614174000"),
            StableIds.stableIntId("123e4567-e89b-12d3-a456-426614174000")
        )
    }

    @Test
    fun matchesStringHashCodeContract() {
        val id = "task-id-42"
        assertEquals(id.hashCode(), StableIds.stableIntId(id))
    }

    @Test
    fun differentIdsYieldDifferentIds() {
        assertNotEquals(
            StableIds.stableIntId("task-a"),
            StableIds.stableIntId("task-b")
        )
    }
}
