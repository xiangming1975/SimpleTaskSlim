package nl.mpcjanssen.simpletask

import nl.mpcjanssen.simpletask.task.Task

/**
 * No-Lua build: scripting is disabled.
 * Behaves like a default configuration that defines no Lua callbacks.
 */
object Interpreter : AbstractInterpreter() {
    override fun tasklistTextSize(): Float? = null

    override fun configTheme(): String? = null

    override fun onFilterCallback(moduleName: String, t: Task): Pair<Boolean, String> =
        Pair(true, "true")

    override fun hasFilterCallback(moduleName: String): Boolean = false

    override fun hasOnSortCallback(moduleName: String): Boolean = false

    override fun hasOnGroupCallback(moduleName: String): Boolean = false

    override fun onSortCallback(moduleName: String, t: Task): String = ""

    override fun onGroupCallback(moduleName: String, t: Task): String? = null

    override fun onDisplayCallback(moduleName: String, t: Task): String? = null

    override fun onAddCallback(t: Task): Task? = null

    override fun onTextSearchCallback(
        moduleName: String,
        input: String,
        search: String,
        caseSensitive: Boolean
    ): Boolean? = null

    override fun evalScript(moduleName: String?, script: String?): AbstractInterpreter = this

    override fun clearOnFilter(moduleName: String) {
    }
}
