package nl.mpcjanssen.simpletask.usecase

import nl.mpcjanssen.simpletask.task.Task

/**
 * Pure helpers shared by the complete/archive and undo-complete flows. They contain no
 * Android dependencies, so they can be unit tested directly.
 */
object ArchiveOps {
    /**
     * Build the lines that are appended to done.txt when archiving tasks.
     */
    fun archivedLines(tasks: List<Task>, useUUIDs: Boolean): List<String> {
        return tasks.map { it.inFileFormat(useUUIDs) }
    }

    /**
     * Remove each archived line from the done.txt content as a multiset: duplicated
     * task lines are removed only as many times as they were archived. Order is kept.
     */
    fun removeLines(doneLines: List<String>, archivedLines: List<String>): List<String> {
        val counts = HashMap<String, Int>()
        archivedLines.forEach { line ->
            counts[line] = (counts[line] ?: 0) + 1
        }
        val remaining = ArrayList<String>(doneLines.size)
        doneLines.forEach { line ->
            val count = counts[line] ?: 0
            if (count > 0) {
                counts[line] = count - 1
            } else {
                remaining.add(line)
            }
        }
        return remaining
    }

    /**
     * Serialize remaining lines with the given end-of-line marker. An empty result
     * produces an empty file content.
     */
    fun serialize(lines: List<String>, eol: String): String {
        return if (lines.isEmpty()) "" else lines.joinToString(eol) + eol
    }
}
