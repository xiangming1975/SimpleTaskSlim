package nl.mpcjanssen.simpletask

import android.app.Application
import android.app.Activity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nl.mpcjanssen.simpletask.remote.FileStore
import nl.mpcjanssen.simpletask.task.Priority
import nl.mpcjanssen.simpletask.task.Task

/**
 * UI state of the main screen.
 *
 * Events from [AppEvents] are translated into monotonically increasing version
 * counters. Consumers (Simpletask) remember the last seen value per field and
 * refresh when it moves. Rules:
 *  - `taskListVersion`: the in-memory task list changed; re-filter the adapter.
 *  - `selectionVersion`: selection changed; rebind rows and options menu.
 *  - `syncInProgress`: exact sync state, not a counter.
 *  - `fontVersion` / `themeVersion` / `datebarVersion`: appearance changed.
 *  - `authFailedVersion`: file-store auth failed; show the login screen.
 *  - `changesPending` / `isOnline`: current connectivity snapshot, not counters.
 * New event types must map to an existing or new explicit field; never infer
 * meaning from which counter the consumer happens to watch.
 */
data class MainUiState(
    val taskListVersion: Long = 0L,
    val selectionVersion: Long = 0L,
    val syncInProgress: Boolean = false,
    val changesPending: Boolean = false,
    val isOnline: Boolean = true,
    val fontVersion: Int = 0,
    val themeVersion: Int = 0,
    val datebarVersion: Int = 0,
    val authFailedVersion: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val repository = TasksRepository()

    private val _uiState = MutableStateFlow(
        MainUiState(
            changesPending = TodoApplication.config.changesPending,
            isOnline = FileStore.isOnline
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            AppEvents.events.collect { event ->
                _uiState.update { state ->
                    when (event) {
                        AppEvent.TaskListChanged -> state.copy(
                            taskListVersion = state.taskListVersion + 1,
                            changesPending = TodoApplication.config.changesPending,
                            isOnline = FileStore.isOnline
                        )
                        AppEvent.SelectionChanged -> state.copy(
                            selectionVersion = state.selectionVersion + 1
                        )
                        AppEvent.SyncStart -> state.copy(syncInProgress = true)
                        AppEvent.SyncDone -> state.copy(
                            syncInProgress = false,
                            changesPending = TodoApplication.config.changesPending,
                            isOnline = FileStore.isOnline
                        )
                        AppEvent.UpdateStateIndicator -> state.copy(
                            changesPending = TodoApplication.config.changesPending,
                            isOnline = FileStore.isOnline
                        )
                        AppEvent.MainFontSizeChanged -> state.copy(
                            fontVersion = state.fontVersion + 1
                        )
                        AppEvent.ThemeChanged -> state.copy(
                            themeVersion = state.themeVersion + 1
                        )
                        AppEvent.DatebarSizeChanged -> state.copy(
                            datebarVersion = state.datebarVersion + 1
                        )
                        AppEvent.AuthFailed -> state.copy(
                            authFailedVersion = state.authFailedVersion + 1
                        )
                        else -> state
                    }
                }
            }
        }
    }

    fun reload(reason: String) = repository.reload(reason)
    fun toggleSelection(task: Task) = repository.toggleSelection(task)
    fun selectTask(task: Task) = repository.selectTask(task)
    fun selectAll(tasks: List<Task>) = repository.selectAll(tasks)
    fun clearSelection() = repository.clearSelection()
    fun completeAndArchive(tasks: List<Task>): List<Task> =
        repository.completeAndArchive(
            tasks, TodoApplication.config.hasKeepPrio, TodoApplication.config.hasAppendAtEnd
        )
    fun undoComplete(
        tasks: List<Task>,
        recurrenceExtras: List<Task>,
        originalPriorities: Map<Task, Priority>
    ) = repository.undoComplete(tasks, recurrenceExtras, originalPriorities)
    fun uncomplete(tasks: List<Task>) = repository.uncomplete(tasks)
    fun delete(tasks: List<Task>) = repository.delete(tasks)
    fun restore(tasks: List<Task>) = repository.restore(tasks)
    fun prioritize(tasks: List<Task>, priority: Priority) = repository.prioritize(tasks, priority)
    fun defer(dateString: String, tasks: List<Task>, dateType: DateType) =
        repository.defer(dateString, tasks, dateType)
    fun notifyChanged() = repository.notifyChanged()
    fun setShowCompleted(show: Boolean) = repository.setShowCompleted(show)
    fun editTasks(activity: Activity, tasks: List<Task>, prefill: String) =
        repository.editTasks(activity, tasks, prefill)
}
