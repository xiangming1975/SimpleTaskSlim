package nl.mpcjanssen.simpletask.task

/**
 * A applyFilter that matches Tasks containing the specified text
 */
class ByTextFilter(
    searchText: String?,
    internal val isCaseSensitive: Boolean
) : TaskFilter {
    val text = searchText ?: ""

    private val parts: List<String>
        get() = cased(text).split("\\s".toRegex()).dropLastWhile { it.isEmpty() }

    override fun apply(task: Task): Boolean {
        return cased(task.text).let { taskText ->
            !parts.any { it.isNotEmpty() && !taskText.contains(it) }
        }
    }

    private fun cased(t: String): String {
        return if (isCaseSensitive) t else t.uppercase()
    }
}