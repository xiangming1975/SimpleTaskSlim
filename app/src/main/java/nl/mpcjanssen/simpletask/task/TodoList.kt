package nl.mpcjanssen.simpletask.task

import android.app.Activity
import android.content.Intent
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.Log
import nl.mpcjanssen.simpletask.*
import nl.mpcjanssen.simpletask.remote.FileStore
import nl.mpcjanssen.simpletask.remote.IFileStore
import nl.mpcjanssen.simpletask.util.*
import java.io.File
import java.util.*
import kotlin.collections.ArrayList

/**
 * Implementation of the in memory representation of the Todo list
 * uses an ActionQueue to ensure modifications and access of the underlying todo list are
 * sequential. If this is not done properly the result is a likely ConcurrentModificationException.

 * @author Mark Janssen
 */
class TodoList(val config: Config) {
    private var timer: CountDownTimer? = null
    private var mLists: MutableList<String>? = null
    private var mTags: MutableList<String>? = null
    private var todoItems = emptyList<Task>().toMutableList()
    private val doneItems = ArrayList<Task>()
    val pendingEdits = HashSet<Task>()
    internal val tag = TodoList::class.java.simpleName

    init {
        config.todoList?.let { todoItems.addAll(it.asSequence()) }
        if (config.showCompletedTasks) loadDoneTasks()
    }

    fun loadDoneTasks() {
        doneItems.clear()
        try {
            val doneFile = config.doneFile
            if (doneFile.exists()) {
                doneFile.readLines().forEach { line ->
                    if (line.isNotBlank()) {
                        val task = Task(line)
                        if (task.isCompleted()) doneItems.add(task)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Loading done.txt failed", e)
        }
    }

    fun clearDoneTasks() {
        doneItems.clear()
    }

    fun isDoneTask(task: Task): Boolean = doneItems.any { it === task }

    fun add(items: List<Task>, atEnd: Boolean) {
        Log.d(tag, "Add task ${items.size} atEnd: $atEnd")
        val updatedItems = items.map { item ->
            Interpreter.onAddCallback(item) ?: item
        }
        if (atEnd) {
            todoItems.addAll(updatedItems)
        } else {
            todoItems.addAll(0, updatedItems)
        }
        mLists = null
        mTags = null
    }

    fun add(t: Task, atEnd: Boolean) {
        add(listOf(t), atEnd)
    }

    fun removeAll(tasks: List<Task>) {
        Log.d(tag, "Remove")
        pendingEdits.removeAll(tasks)
        todoItems.removeAll(tasks)
        mLists = null
        mTags = null
    }

    fun size(): Int {
        return todoItems.size
    }

    val priorities: ArrayList<Priority>
        get() {
            val res = HashSet<Priority>()
            todoItems.forEach {
                res.add(it.priority)
            }
            val ret = ArrayList(res)
            ret.sort()
            return ret
        }

    val contexts: List<String>
        get() {
            val lists = mLists
            if (lists != null) {
                return lists
            }
            val res = HashSet<String>()
            todoItems.forEach { t ->
                t.lists?.let { res.addAll(it) }

            }
            val newLists = res.toMutableList()
            mLists = newLists
            return newLists
        }

    val projects: List<String>
        get() {
            val tags = mTags
            if (tags != null) {
                return tags
            }
            val res = HashSet<String>()
            todoItems.forEach { t ->
                t.tags?.let { res.addAll(it) }
            }
            val newTags = res.toMutableList()
            mTags = newTags
            return newTags
        }

    fun uncomplete(items: List<Task>) {
        Log.d(tag, "Uncomplete")
        val restored = items.filter { isDoneTask(it) }
        if (restored.isNotEmpty()) {
            val remaining = doneItems.filterNot { d -> restored.any { it === d } }
            val text = if (remaining.isEmpty()) "" else
                remaining.joinToString(config.eol) { it.inFileFormat(config.useUUIDs) } + config.eol
            try {
                // Write done.txt before mutating in-memory state. If writing fails, keep the
                // task in done.txt and in memory so it can be retried instead of being duplicated
                // or silently removed.
                FileStore.writeFile(config.doneFile, text)
            } catch (e: Exception) {
                Log.e(tag, "Failed to update done.txt", e)
                showToastShort(TodoApplication.app, "Could not update done.txt")
                return
            }
            restored.forEach { it.markIncomplete() }
            doneItems.removeAll(restored)
            todoItems.addAll(restored)
            mLists = null
            mTags = null
        }
        items.filterNot { t -> restored.any { it === t } }.forEach {
            it.markIncomplete()
        }
    }

    fun complete(tasks: List<Task>, keepPrio: Boolean, extraAtEnd: Boolean): List<Task> {
        Log.d(tag, "Complete")
        val recurrenceExtras = ArrayList<Task>()
        for (task in tasks) {
            val extra = task.markComplete(todayAsString)
            if (extra != null) {
                recurrenceExtras.add(extra)
                if (extraAtEnd) {
                    todoItems.add(extra)
                } else {
                    todoItems.add(0, extra)
                }
            }
            if (!keepPrio) {
                task.priority = Priority.NONE
            }
        }
        return recurrenceExtras
    }

    fun prioritize(tasks: List<Task>, prio: Priority) {
        Log.d(tag, "Complete")
        tasks.map { it.priority = prio }
    }

    fun defer(deferString: String, tasks: List<Task>, dateType: DateType) {
        Log.d(tag, "Defer")
        tasks.forEach {
            when (dateType) {
                DateType.DUE -> it.deferDueDate(deferString, todayAsString)
                DateType.THRESHOLD -> it.deferThresholdDate(deferString, todayAsString)
            }
        }
    }

    fun update(org: Collection<Task>, updated: List<Task>, addAtEnd: Boolean) {
        val smallestSize = org.zip(updated) { orgTask, updatedTask ->
            val idx = todoItems.indexOf(orgTask)
            if (idx != -1) {
                updatedTask.id = orgTask.id
                todoItems[idx] = updatedTask
            } else {
                todoItems.add(updatedTask)
            }
            1
        }.size
        removeAll(org.toMutableList().drop(smallestSize))
        add(updated.toMutableList().drop(smallestSize), addAtEnd)
    }

    val selectedTasks: List<Task>
        get() {
            return todoItems.toList().filter { it.selected }
        }

    val fileFormat: String
        get() = todoItems.toList().joinToString(separator = "\n", transform = {
            it.inFileFormat(config.useUUIDs)
        })

    fun notifyTasklistChanged(
        todoFile: File,
        save: Boolean,
        refreshMainUI: Boolean = true,
        forceKeepSelection: Boolean = false
    ) {
        Log.d(tag, "Notified changed")
        if (save) {
            save(FileStore, todoFile, eol = config.eol)
        }
        if (selectedTasks.isEmpty()) {
            broadcastRefreshSelection(TodoApplication.app.localBroadCastManager)
        } else if (!config.hasKeepSelection && !forceKeepSelection) {
            clearSelection()
        }
        mLists = null
        mTags = null
        if (refreshMainUI) {
            broadcastTasklistChanged(TodoApplication.app.localBroadCastManager)
        } else {
            broadcastRefreshWidgets(TodoApplication.app.localBroadCastManager)
        }
    }

    private fun startAddTaskActivity(act: Activity, prefill: String) {
        Log.d(tag, "Start add/edit task activity")
        val intent = Intent(act, AddTask::class.java)
        intent.putExtra(Constants.EXTRA_PREFILL_TEXT, prefill)
        act.startActivity(intent)
    }

    fun getMultiComparator(filter: Query, caseSensitive: Boolean): MultiComparator {
        val sorts = filter.getSort(config.defaultSorts)
        return MultiComparator(
            sorts,
            TodoApplication.app.today,
            caseSensitive,
            filter.createIsThreshold,
            filter.luaModule
        )
    }

    fun getSortedTasks(filter: Query, caseSensitive: Boolean, includeDone: Boolean = true): Pair<List<Task>, Int> {
        Log.d(tag, "Getting sorted and filtered tasks")
        val start = SystemClock.elapsedRealtime()
        val comp = getMultiComparator(filter, caseSensitive)
        val listCopy = todoItems.toList()
        val itemsToSort = if (comp.fileOrder) {
            listCopy
        } else {
            listCopy.reversed()
        }
        val sortedItems = itemsToSort.sortedWith(comp.comparator)
        val result = filter.applyFilter(sortedItems, showSelected = true)
        val allDoneTasks = if (includeDone && config.showCompletedTasks) doneItems.toList() else emptyList()
        // Completed tasks loaded from done.txt must obey the same query filter as active tasks.
        val doneTasks = if (allDoneTasks.isEmpty()) emptyList() else
            filter.applyFilter(allDoneTasks, showSelected = false)
        val visibleTasks = result.filterNot { it.isCompleted() } +
            result.filter { it.isCompleted() } + doneTasks
        val end = SystemClock.elapsedRealtime()
        Log.d(tag, "Sorting and filtering tasks took ${end - start} ms")
        return Pair(visibleTasks, listCopy.size + allDoneTasks.size)
    }

    fun reload(reason: String = "") {
        FileStoreActionQueue.add("Reload") {
            Log.d(tag, "Reload: $reason")

            val todoFile = config.todoFile
            if (config.changesPending && FileStore.isOnline) {
                Log.i(tag, "Not loading, changes pending")
                Log.i(tag, "Saving instead of loading")
                save(FileStore, todoFile, eol = config.eol)
            } else {
                reloadaction(todoFile)
            }

        }
    }

    /**
     * Add shared/background tasks after reloading the current file, all in one queued
     * operation so a pending reload cannot overwrite the newly added tasks.
     */
    fun addFromBackground(tasks: List<Task>, onComplete: (Boolean) -> Unit = {}) {
        FileStoreActionQueue.add("Add background tasks") {
            val file = config.todoFile
            val reloaded = if (file.exists()) reloadaction(file) else true
            if (!reloaded) {
                Log.w(tag, "Not adding background tasks because reload failed")
                runOnMainThread(Runnable { onComplete(false) })
                return@add
            }
            add(tasks, config.hasAppendAtEnd)
            notifyTasklistChanged(config.todoFile, save = true, refreshMainUI = true)
            runOnMainThread(Runnable { onComplete(true) })
        }
    }

    private fun reloadaction(file: File): Boolean {
        Log.d(tag, "Executing reloadaction")
        broadcastFileSyncStart(TodoApplication.app.localBroadCastManager)
        var loaded = true
        val needSync = FileStore.needSync(file)
        if (needSync) {
            Log.i(tag, "Remote version is different, sync")
            try {
                val items = FileStore.loadTasksFromFile(file)

                val newTodoItems = items.map { Task(it) }.toMutableList()
                synchronized(todoItems) {
                    Log.d(tag, "Fill todolist with ${items.size} items")
                    todoItems = newTodoItems
                    config.todoList = todoItems.toList()
                }
                if (config.showCompletedTasks) loadDoneTasks() else clearDoneTasks()
                mLists = null
                mTags = null
                // Update cache
                notifyTasklistChanged(file, save = false, refreshMainUI = true)
            } catch (e: Exception) {
                loaded = false
                Log.e(tag, "TodoList load failed: ${file.path}", e)
                showToastShort(TodoApplication.app, "Loading of todo file failed")
            }
            Log.i(tag, "TodoList loaded from filestore")
        } else {
            Log.i(tag, "Remote version is same, load from cache")
        }
        broadcastFileSyncDone(TodoApplication.app.localBroadCastManager)
        return loaded
    }

    private fun save(fileStore: IFileStore, todoFile: File, eol: String) {
        Log.d(tag, "Save: ${todoFile.path}")
        config.changesPending = true
        broadcastUpdateStateIndicator(TodoApplication.app.localBroadCastManager)
        val lines = todoItems.toList().let {
            config.todoList = it
            it.map {
                it.inFileFormat(config.useUUIDs)
            }
        }

        // Update cache
        runOnMainThread {
            timer?.apply { cancel() }
            val saveAction = {
                FileStoreActionQueue.add("Save") {
                    broadcastFileSyncStart(TodoApplication.app.localBroadCastManager)
                    try {
                        Log.i(tag, "Saving todo list, size ${lines.size}")
                        val newFile =
                            fileStore.saveTasksToFile(todoFile, lines, eol = eol).canonicalPath

                        if (config.changesPending) {
                            // Remove the red bar
                            config.changesPending = false
                            broadcastUpdateStateIndicator(TodoApplication.app.localBroadCastManager)
                        }
                        if (newFile != todoFile.canonicalPath) {
                            // The file was written under another name.
                            // Usually this means the was a conflict.
                            Log.i(tag, "Filename was changed remotely. New name is: $newFile")
                            showToastLong(
                                TodoApplication.app,
                                "Filename was changed remotely. New name is: $newFile"
                            )
                            TodoApplication.app.switchTodoFile(File(newFile))
                        }
                    } catch (e: Exception) {
                        Log.e(tag, "TodoList save to ${todoFile.path} failed", e)
                        config.changesPending = true
                        if (fileStore.isOnline) {
                            showToastShort(TodoApplication.app, "Saving of todo file failed")
                        }
                    }
                    broadcastFileSyncDone(TodoApplication.app.localBroadCastManager)
                }
            }
            val idleSeconds = TodoApplication.config.idleBeforeSaveSeconds

            timer = object : CountDownTimer(idleSeconds * 1000L, 1000) {
                override fun onFinish() {
                    Log.d(tag, "Executing pending Save")
                    saveAction()
                }

                override fun onTick(p0: Long) {
                    Log.d(tag, "Scheduled save in $p0")
                }
            }.start()

        }
    }

    fun archive(todoFile: File, doneFile: File, tasks: List<Task>, eol: String) {
        Log.d(tag, "Archive ${tasks.size} tasks")

        FileStoreActionQueue.add("Append to file") {
            broadcastFileSyncStart(TodoApplication.app.localBroadCastManager)
            try {
                FileStore.appendTaskToFile(
                    doneFile,
                    tasks.map { it.inFileFormat(useUUIDs = TodoApplication.config.useUUIDs) },
                    eol
                )
                removeAll(tasks)
                if (config.showCompletedTasks) doneItems.addAll(tasks)
                notifyTasklistChanged(todoFile, save = true, refreshMainUI = true)
            } catch (e: Exception) {
                Log.e(tag, "Task archiving failed", e)
                showToastShort(TodoApplication.app, "Task archiving failed")
            }
            broadcastFileSyncDone(TodoApplication.app.localBroadCastManager)
        }
    }

    /**
     * Complete a task and persist the result via the single completion path shared by the UI
     * and the notification "Done" service.
     */
    fun completeAndArchive(tasks: List<Task>, keepPrio: Boolean, extraAtEnd: Boolean): List<Task> {
        val extras = complete(tasks, keepPrio, extraAtEnd)
        val todoFile = config.todoFile
        val doneFile = config.doneFile
        if (todoFile.canonicalPath == doneFile.canonicalPath) {
            notifyTasklistChanged(todoFile, save = true, refreshMainUI = true)
        } else {
            archive(todoFile, doneFile, tasks, config.eol)
        }
        return extras
    }

    /**
     * Undo a recent completion/archive. Runs on the same serialized queue as archive(), so
     * it sees the final archived state and removes the matching lines from done.txt before
     * restoring the tasks to todoItems.
     */
    fun undoComplete(
        tasks: List<Task>,
        recurrenceExtras: List<Task> = emptyList(),
        originalPriorities: Map<Task, Priority> = emptyMap()
    ) {
        if (tasks.isEmpty()) return
        FileStoreActionQueue.add("Undo complete") {
            recurrenceExtras.forEach { removeAll(listOf(it)) }
            val stillInTodo = tasks.filter { t -> todoItems.any { it === t } }
            val archived = tasks.filterNot { t -> stillInTodo.any { it === t } }
            if (archived.isNotEmpty()) {
                val doneFile = config.doneFile
                try {
                    if (doneFile.exists()) {
                        val counts = HashMap<String, Int>()
                        archived.forEach { t ->
                            val line = t.inFileFormat(config.useUUIDs)
                            counts[line] = (counts[line] ?: 0) + 1
                        }
                        val remaining = ArrayList<String>()
                        doneFile.readLines().forEach { line ->
                            val count = counts[line] ?: 0
                            if (count > 0) {
                                counts[line] = count - 1
                            } else {
                                remaining.add(line)
                            }
                        }
                        val text = if (remaining.isEmpty()) "" else
                            remaining.joinToString(config.eol) + config.eol
                        FileStore.writeFile(doneFile, text)
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Failed to undo archive", e)
                    showToastShort(TodoApplication.app, "Could not undo completion")
                    return@add
                }
                archived.forEach { it.markIncomplete() }
                doneItems.removeAll { d -> archived.any { it === d } }
                todoItems.addAll(0, archived)
            }
            stillInTodo.forEach { it.markIncomplete() }
            // Restore priorities only after the done.txt line matching above; matching
            // uses the completed form of the task (which may have lost its priority).
            originalPriorities.forEach { (task, priority) -> task.priority = priority }
            mLists = null
            mTags = null
            notifyTasklistChanged(config.todoFile, save = true, refreshMainUI = true)
        }
    }

    fun moveAbove(other: Task, itemToMove: Task) {
        val oldIndex = todoItems.indexOf(itemToMove)
        var newIndex = todoItems.indexOf(other)
        if (oldIndex == -1 || newIndex == -1) return
        todoItems.removeAt(oldIndex)
        if (oldIndex < newIndex) newIndex--
        todoItems.add(newIndex.coerceIn(0, todoItems.size), itemToMove)
    }

    fun moveBelow(other: Task, itemToMove: Task) {
        val oldIndex = todoItems.indexOf(itemToMove)
        var newIndex = todoItems.indexOf(other)
        if (oldIndex == -1 || newIndex == -1) return
        todoItems.removeAt(oldIndex)
        if (oldIndex < newIndex) newIndex--
        todoItems.add((newIndex + 1).coerceIn(0, todoItems.size), itemToMove)
    }

    fun isSelected(item: Task): Boolean = item.selected

    fun numSelected(): Int {
        return todoItems.toList().count { it.selected }
    }

    fun selectTasks(items: List<Task>) {
        Log.d(tag, "Select")
        items.filterNot { isDoneTask(it) }.forEach { selectTask(it) }
        broadcastRefreshSelection(TodoApplication.app.localBroadCastManager)
    }

    private fun selectTask(item: Task?) {
        item?.selected = true
    }

    private fun unSelectTask(item: Task) {
        item.selected = false
    }

    fun unSelectTasks(items: List<Task>) {
        Log.d(tag, "Unselect")
        items.forEach { unSelectTask(it) }
        broadcastRefreshSelection(TodoApplication.app.localBroadCastManager)

    }

    fun clearSelection() {
        Log.d(tag, "Clear selection")
        todoItems.iterator().forEach { it.selected = false }
        broadcastRefreshSelection(TodoApplication.app.localBroadCastManager)

    }

    fun getTaskIndex(t: Task): Int {
        return todoItems.indexOf(t)
    }

    fun getTaskAt(idx: Int): Task? {
        return todoItems.getOrNull(idx)
    }

    fun getTaskWithId(id: String): Task? {
        return todoItems.find { it.id == id || it.uuid == id }
    }

    fun each(callback: (Task) -> Unit) {
        todoItems.forEach { callback.invoke(it) }
    }

    fun editTasks(from: Activity, tasks: List<Task>, prefill: String) {
        Log.d(tag, "Edit tasks")
        pendingEdits.addAll(tasks)
        startAddTaskActivity(from, prefill)
    }

    fun clearPendingEdits() {
        Log.d(tag, "Clear selection")
        pendingEdits.clear()
    }
}