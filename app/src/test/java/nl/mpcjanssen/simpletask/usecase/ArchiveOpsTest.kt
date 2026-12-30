package nl.mpcjanssen.simpletask.usecase

import nl.mpcjanssen.simpletask.task.Task
import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveOpsTest {
    @Test
    fun archivedLinesUsesFileFormat() {
        val lines = ArchiveOps.archivedLines(listOf(Task("x 2020-01-01 buy milk")), false)
        assertEquals(listOf("x 2020-01-01 buy milk"), lines)
    }

    @Test
    fun removeLinesIsMultisetAware() {
        val done = listOf("a", "b", "a", "c")
        val remaining = ArchiveOps.removeLines(done, listOf("a", "a"))
        assertEquals(listOf("b", "c"), remaining)
    }

    @Test
    fun removeLinesIgnoresLinesNotPresent() {
        val done = listOf("a", "b")
        val remaining = ArchiveOps.removeLines(done, listOf("a", "a", "zzz"))
        assertEquals(listOf("b"), remaining)
    }

    @Test
    fun removeLinesPreservesOrder() {
        val done = listOf("z", "m", "a", "m", "q")
        val remaining = ArchiveOps.removeLines(done, listOf("m", "z", "q"))
        assertEquals(listOf("a", "m"), remaining)
    }

    @Test
    fun removeLinesHandlesEmptyInputs() {
        assertEquals(emptyList<String>(), ArchiveOps.removeLines(emptyList(), listOf("a")))
        assertEquals(listOf("a"), ArchiveOps.removeLines(listOf("a"), emptyList()))
    }

    @Test
    fun serializeJoinsWithEol() {
        assertEquals("", ArchiveOps.serialize(emptyList(), "\n"))
        assertEquals("a\nb\n", ArchiveOps.serialize(listOf("a", "b"), "\n"))
        assertEquals("a\r\n", ArchiveOps.serialize(listOf("a"), "\r\n"))
    }
}
