package nl.mpcjanssen.simpletask

import android.app.Activity
import nl.mpcjanssen.simpletask.task.Priority
import nl.mpcjanssen.simpletask.task.Task
import nl.mpcjanssen.simpletask.task.TodoList
import nl.mpcjanssen.simpletask.util.Config

/**
 * Repository boundary for task list mutations. Activities/ViewModels should call
 * this class instead of mutating TodoList directly for write operations.
 */
class TasksRepository(
    private val todoListProvider: () -> TodoList = { TodoApplication.todoList },
    private val configProvider: () -> Config = { TodoApplication.config }
) {
    private val todoList: TodoList
        get() = todoListProvider()
    private val config: Config
        get() = configProvider()

    fun reload(reason: String) {
        todoList.reload(reason)
    }

    fun toggleSelection(task: Task) {
        if (todoList.isSelected(task)) {
            todoList.unSelectTasks(listOf(task))
        } else {
            todoList.selectTasks(listOf(task))
        }
    }

    fun selectTask(task: Task) {
        if (!todoList.isSelected(task)) {
            todoList.selectTasks(listOf(task))
        }
    }

    fun selectAll(tasks: List<Task>) {
        todoList.selectTasks(tasks)
    }

    fun clearSelection() {
        todoList.clearSelection()
    }

    fun completeAndArchive(tasks: List<Task>, keepPrio: Boolean, appendAtEnd: Boolean): List<Task> {
        return todoList.completeAndArchive(tasks, keepPrio, appendAtEnd)
    }

    fun undoComplete(
        tasks: List<Task>,
        recurrenceExtras: List<Task>,
        originalPriorities: Map<Task, Priority>
    ) {
        todoList.undoComplete(tasks, recurrenceExtras, originalPriorities)
    }

    fun uncomplete(tasks: List<Task>) {
        todoList.uncomplete(tasks)
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun delete(tasks: List<Task>) {
        todoList.removeAll(tasks)
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun restore(tasks: List<Task>) {
        todoList.add(tasks, config.hasAppendAtEnd)
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun prioritize(tasks: List<Task>, priority: Priority) {
        todoList.prioritize(tasks, priority)
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun defer(dateString: String, tasks: List<Task>, dateType: DateType) {
        todoList.defer(dateString, tasks, dateType)
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun notifyChanged() {
        todoList.notifyTasklistChanged(config.todoFile, true)
    }

    fun setShowCompleted(show: Boolean) {
        config.showCompletedTasks = show
        val query = config.mainQuery
        query.hideCompleted = !show
        config.mainQuery = query
        if (show) {
            todoList.loadDoneTasks()
        } else {
            todoList.clearDoneTasks()
        }
    }

    fun editTasks(activity: Activity, tasks: List<Task>, prefill: String) {
        todoList.editTasks(activity, tasks, prefill)
    }
}
