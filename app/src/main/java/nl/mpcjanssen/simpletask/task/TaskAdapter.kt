package nl.mpcjanssen.simpletask.task

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Paint
import android.text.SpannableString
import android.text.Spanned.*
import android.text.TextUtils
import android.text.style.StrikethroughSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import nl.mpcjanssen.simpletask.*
import nl.mpcjanssen.simpletask.databinding.ListHeaderBinding
import nl.mpcjanssen.simpletask.databinding.ListItemBinding
import nl.mpcjanssen.simpletask.usecase.OrderOps
import nl.mpcjanssen.simpletask.util.*
import java.util.ArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class TaskViewHolder(itemView: View, val viewType: Int) : RecyclerView.ViewHolder(itemView)

class TaskAdapter(
    val completeAction: (Task) -> Unit,
    val unCompleteAction: (Task) -> Unit,
    val onClickAction: (Task) -> Unit,
    val onLongClickAction: (Task) -> Unit = {},
    val startDragAction: (RecyclerView.ViewHolder) -> Unit = {},
    var onManualOrderApplied: (List<String>) -> Unit = {},
    var onRetryLoad: () -> Unit = {},
    var onClearFilter: () -> Unit = {},
    var onAddTask: () -> Unit = {}
) : RecyclerView.Adapter<TaskViewHolder>() {
    lateinit var query: Query
    val tag = "TaskAdapter"
    var textSize: Float = 14.0F

    private companion object {
        // Id for the fixed trailing tap-to-add row; must differ from NO_ID (-1).
        const val EMPTY_ITEM_ID = -2L
    }

    init {
        // Stable ids let RecyclerView reuse/animate rows across DiffUtil updates.
        setHasStableIds(true)
    }
    override fun getItemCount(): Int {
        return visibleLines.size + 1
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = when (viewType) {
            0 -> {
                // Header
                val layout = if (TodoApplication.config.uppercaseHeaders) {
                    R.layout.drawer_list_header_uppercase
                } else {
                    R.layout.drawer_list_header
                }
                LayoutInflater.from(parent.context).inflate(layout, parent, false)
            }

            1 -> {
                // Task
                LayoutInflater.from(parent.context).inflate(R.layout.list_item, parent, false)
            }

            else -> {
                // Empty state at end
                LayoutInflater.from(parent.context).inflate(R.layout.empty_list_item, parent, false)
            }
        }
        return TaskViewHolder(view, viewType)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        when (holder.viewType) {
            0 -> bindHeader(holder, position)
            1 -> bindTask(holder, position)
            else -> bindEmptyState(holder)
        }
    }

    /**
     * Trailing row doubles as the empty-state view: it shows why the list is
     * empty and offers the matching one-tap action (report §2.2).
     */
    private fun bindEmptyState(holder: TaskViewHolder) {
        val view = holder.itemView
        val text = view.findViewById<TextView>(R.id.empty_state_text) ?: return
        val query = query
        val hasActiveFilter = query.hasFilter()
        val (messageRes, actionLabelRes) = when {
            !TodoApplication.todoList.isLoaded -> {
                R.string.empty_state_load_failed to R.string.empty_state_action_retry
            }
            hasActiveFilter -> {
                R.string.empty_state_filtered to R.string.empty_state_action_clear_filter
            }
            else -> {
                R.string.empty_state_no_tasks to R.string.empty_state_action_add
            }
        }
        text.text = "${view.context.getString(messageRes)}\n${view.context.getString(actionLabelRes)}"
        view.setOnClickListener {
            when {
                !TodoApplication.todoList.isLoaded -> onRetryLoad()
                hasActiveFilter -> onClearFilter()
                else -> onAddTask()
            }
        }
    }

    private fun bindHeader(holder: TaskViewHolder, position: Int) {
        val binding = ListHeaderBinding.bind(holder.itemView)
        val t = binding.listHeaderTitle
        val line = visibleLines[position]
        t.text = line.title
        t.textSize = textSize
    }

    private fun bindTask(holder: TaskViewHolder, position: Int) {
        val binding = ListItemBinding.bind(holder.itemView)
        val line = visibleLines[position]
        val task = line.task ?: return
        val view = holder.itemView
        val taskText = binding.tasktext
        val taskAge = binding.taskage
        val taskDue = binding.taskdue
        val taskThreshold = binding.taskthreshold

        if (!TodoApplication.config.hasExtendedTaskView) {
            binding.datebar.visibility = View.GONE
        }
        val tokensToShowFilter: (it: TToken) -> Boolean = {
            when (it) {
                is UUIDToken -> false
                is CreateDateToken -> false
                is CompletedToken -> false
                is CompletedDateToken -> !TodoApplication.config.hasExtendedTaskView
                is DueDateToken -> !TodoApplication.config.hasExtendedTaskView
                is ThresholdDateToken -> !TodoApplication.config.hasExtendedTaskView
                is ListToken -> !query.hideLists
                is TagToken -> !query.hideTags
                else -> true
            }
        }
        val txt = Interpreter.onDisplayCallback(query.luaModule, task) ?: task.showParts(
            tokensToShowFilter
        )
        val ss = SpannableString(txt)

        val secondaryColor = resolveThemeColor(
            TodoApplication.app, android.R.attr.textColorSecondary
        )
        task.lists?.mapTo(ArrayList()) { "@$it" }?.let { setColor(ss, secondaryColor, it) }
        task.tags?.mapTo(ArrayList()) { "+$it" }?.let { setColor(ss, secondaryColor, it) }

        val priorityColor: Int
        val priority = task.priority
        priorityColor = when (priority) {
            Priority.A -> ContextCompat.getColor(TodoApplication.app, R.color.simple_red_dark)
            Priority.B -> ContextCompat.getColor(TodoApplication.app, R.color.simple_orange_dark)
            Priority.C -> ContextCompat.getColor(TodoApplication.app, R.color.simple_green_dark)
            Priority.D -> ContextCompat.getColor(TodoApplication.app, R.color.simple_blue_dark)
            else -> ContextCompat.getColor(TodoApplication.app, R.color.gray67)
        }
        setColor(ss, priorityColor, priority.fileFormat)
        val completed = task.isCompleted()

        taskAge.textSize = textSize * TodoApplication.config.dateBarRelativeSize
        taskDue.textSize = textSize * TodoApplication.config.dateBarRelativeSize
        taskThreshold.textSize = textSize * TodoApplication.config.dateBarRelativeSize

        val cb = binding.checkBox

        if (completed) {
            // Log.i( "Striking through " + task.getText());
            ss.setSpan(StrikethroughSpan(), 0, ss.length, SPAN_INCLUSIVE_INCLUSIVE)
            taskAge.paintFlags = taskAge.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            cb.setOnClickListener { unCompleteAction(task) }
        } else {
            taskAge.paintFlags = taskAge.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            cb.setOnClickListener { completeAction(task) }
        }
        taskText.text = ss
        taskText.textSize = textSize
        handleEllipsis(taskText)
        cb.isChecked = completed

        val relAge = getRelativeAge(task, TodoApplication.app)
        val relDue = getRelativeDueDate(task, TodoApplication.app)
        val relativeThresholdDate = getRelativeThresholdDate(task, TodoApplication.app)
        if (!relAge.isNullOrEmpty() && !query.hideCreateDate) {
            taskAge.text = relAge
            taskAge.visibility = View.VISIBLE
        } else {
            taskAge.text = ""
            taskAge.visibility = View.GONE
        }

        if (relDue != null) {
            taskDue.text = relDue
            taskDue.visibility = View.VISIBLE
        } else {
            taskDue.text = ""
            taskDue.visibility = View.GONE
        }
        if (!relativeThresholdDate.isNullOrEmpty()) {
            taskThreshold.text = relativeThresholdDate
            taskThreshold.visibility = View.VISIBLE
        } else {
            taskThreshold.text = ""
            taskThreshold.visibility = View.GONE
        }
        // Set selected state
        // Log.d(tag, "Setting selected state ${TodoList.isSelected(item)}")
        view.isActivated = TodoApplication.todoList.isSelected(task)

        // Set click listeners. Selection state is owned by TodoList and refreshed via
        // broadcast; do not flip the view state locally (it would desync for done tasks,
        // which cannot be selected).
        view.setOnClickListener {
            onClickAction(task)
        }
        view.setOnLongClickListener {
            if (TodoApplication.todoList.isDoneTask(task)) {
                false
            } else {
                onLongClickAction(task)
                true
            }
        }
        binding.dragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                startDragAction(holder)
            }
            // Consume all events on the handle so the row does not also receive a click.
            true
        }
    }

    internal var visibleLines = ArrayList<VisibleLine>()

    private val filterExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TaskFilter").apply { isDaemon = true }
    }
    private val filterGeneration = AtomicInteger(0)

    internal fun setFilteredTasks(caller: Simpletask, newQuery: Query) {
        textSize = TodoApplication.config.tasklistTextSize
        Log.i(tag, "Text size = $textSize")
        query = newQuery
        val generation = filterGeneration.incrementAndGet()
        val oldLines = visibleLines

        caller.runOnUiThread {
            caller.showListViewProgress(true)
        }
        Log.i(tag, "setFilteredTasks called: ${TodoApplication.todoList}")
        filterExecutor.execute {
            val (visibleTasks, total) = TodoApplication.todoList.getSortedTasks(
                newQuery, TodoApplication.config.sortCaseSensitive
            )
            val newVisibleLines = ArrayList<VisibleLine>()
            newVisibleLines.addAll(
                addHeaderLines(
                    visibleTasks, newQuery, getString(R.string.no_header)
                )
            )
            // Diffing is CPU-only; it can safely run off the main thread.
            val diffResult = DiffUtil.calculateDiff(
                VisibleLineDiffCallback(oldLines, newVisibleLines)
            )

            caller.runOnUiThread {
                if (generation != filterGeneration.get()) {
                    // A newer filter request has superseded this result.
                    return@runOnUiThread
                }
                if (caller.isFinishing || caller.isDestroyed) {
                    return@runOnUiThread
                }
                countTotalTasks = total
                countVisibleTasks = visibleTasks.size
                // Dispatch granular updates through DiffUtil; only changed rows rebind.
                val diffResult = DiffUtil.calculateDiff(
                    VisibleLineDiffCallback(oldLines, newVisibleLines)
                )
                visibleLines = newVisibleLines
                caller.showListViewProgress(false)
                if (TodoApplication.config.lastScrollPosition != -1) {
                    val manager = caller.listView.layoutManager as LinearLayoutManager?
                    val position = TodoApplication.config.lastScrollPosition
                    val offset = TodoApplication.config.lastScrollOffset
                    Log.i(tag, "Restoring scroll offset $position, $offset")
                    manager?.scrollToPositionWithOffset(position, offset)
                }
                diffResult.dispatchUpdatesTo(this@TaskAdapter)
            }
        }
    }

    var countVisibleTasks = 0
    var countTotalTasks = 0

    // Get the adapter position for task
    fun getPosition(task: Task): Int {
        val line = TaskLine(task = task)
        return visibleLines.indexOf(line)
    }

    override fun getItemId(position: Int): Long {
        if (position == visibleLines.size) {
            return EMPTY_ITEM_ID
        }
        return when (val line = visibleLines[position]) {
            is HeaderLine -> ("header:" + line.title).hashCode().toLong()
            is TaskLine -> ("task:" + line.task.id).hashCode().toLong()
            else -> position.toLong()
        }
    }

    override fun getItemViewType(position: Int): Int {
        if (position == visibleLines.size) {
            return 2
        }
        val line = visibleLines[position]
        return if (line.header) {
            0
        } else {
            1
        }
    }

    private fun handleEllipsis(taskText: TextView) {
        val noEllipsizeValue = "no_ellipsize"
        val ellipsizeKey = TodoApplication.app.getString(R.string.task_text_ellipsizing_pref_key)
        val ellipsizePref = TodoApplication.config.prefs.getString(ellipsizeKey, noEllipsizeValue)

        if (noEllipsizeValue != ellipsizePref) {
            taskText.ellipsize = when (ellipsizePref) {
                "start" -> TextUtils.TruncateAt.START
                "end" -> TextUtils.TruncateAt.END
                "middle" -> TextUtils.TruncateAt.MIDDLE
                "marquee" -> TextUtils.TruncateAt.MARQUEE
                else -> {
                    Log.w(
                        tag,
                        "Unrecognized preference value for task text ellipsis: {} ! $ellipsizePref"
                    )
                    TextUtils.TruncateAt.MIDDLE
                }
            }
            taskText.maxLines = 1
            taskText.setHorizontallyScrolling(true)
        }
    }

    private inner class VisibleLineDiffCallback(
        private val oldLines: List<VisibleLine>,
        private val newLines: List<VisibleLine>
    ) : DiffUtil.Callback() {
        override fun getOldListSize(): Int = oldLines.size
        override fun getNewListSize(): Int = newLines.size

        override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
            val oldLine = oldLines[oldPos]
            val newLine = newLines[newPos]
            if (oldLine.header != newLine.header) return false
            return when {
                oldLine is HeaderLine && newLine is HeaderLine ->
                    oldLine.title == newLine.title
                oldLine is TaskLine && newLine is TaskLine ->
                    oldLine.task.id == newLine.task.id
                else -> false
            }
        }

        override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean {
            val oldLine = oldLines[oldPos]
            val newLine = newLines[newPos]
            return when {
                oldLine is HeaderLine && newLine is HeaderLine ->
                    oldLine.title == newLine.title
                oldLine is TaskLine && newLine is TaskLine -> {
                    val oldTask = oldLine.task
                    val newTask = newLine.task
                    oldTask === newTask || (
                        oldTask.inFileFormat(TodoApplication.config.useUUIDs) ==
                            newTask.inFileFormat(TodoApplication.config.useUUIDs) &&
                            oldTask.selected == newTask.selected
                        )
                }
                else -> false
            }
        }
    }

    fun canDragLine(visibleLineIndex: Int): Boolean {
        val line = visibleLines.getOrNull(visibleLineIndex) ?: return false
        val task = line.task ?: return false
        return !TodoApplication.todoList.isDoneTask(task)
    }

    fun canMoveVisibleLine(fromIndex: Int, toIndex: Int): Boolean {
        return canDragLine(fromIndex) && canDragLine(toIndex)
    }

    // Updates the UI, but avoids the red line
    fun visuallyMoveLine(fromVisibleLineIndex: Int, toVisibleLineIndex: Int) {
        val lineToMove = visibleLines.removeAt(fromVisibleLineIndex)
        visibleLines.add(toVisibleLineIndex, lineToMove)

        notifyItemMoved(fromVisibleLineIndex, toVisibleLineIndex)
    }

    fun getMovableTaskAt(visibleLineIndex: Int): Task {
        return visibleLines[visibleLineIndex].task
            ?: throw IllegalStateException("Should only be called after canMoveVisibleLine")
    }

    fun persistVisibleOrder() {
        val orderedTasks = visibleLines.mapNotNull { it.task }
            .filterNot { TodoApplication.todoList.isDoneTask(it) }
        TodoApplication.todoList.applyVisibleOrder(orderedTasks)

        // Manual ordering only works with file order. Switch the active query
        // so the dragged order is not re-sorted by other criteria on refresh.
        val manualSorts = OrderOps.manualSorts()
        val manualQuery = TodoApplication.config.mainQuery
        val previousMainSorts = ArrayList(
            manualQuery.getSort(TodoApplication.config.defaultSorts)
        )
        manualQuery.setSort(ArrayList(manualSorts))
        TodoApplication.config.mainQuery = manualQuery
        query = manualQuery
        applySortToWidgets(manualSorts, previousMainSorts)

        TodoApplication.todoList.notifyTasklistChanged(
            TodoApplication.config.todoFile,
            save = true,
            refreshMainUI = true,
            forceKeepSelection = true
        )
        onManualOrderApplied(previousMainSorts)
    }

    /**
     * Switches the main list back to [sorts] and makes widgets that follow the
     * main list's current sort switch with it.
     */
    fun restoreSort(sorts: ArrayList<String>) {
        val manualQuery = TodoApplication.config.mainQuery
        val currentMainSorts = ArrayList(manualQuery.getSort(TodoApplication.config.defaultSorts))
        manualQuery.setSort(ArrayList(sorts))
        TodoApplication.config.mainQuery = manualQuery
        query = manualQuery
        applySortToWidgets(ArrayList(sorts), currentMainSorts)
    }

    private fun applySortToWidgets(
        sorts: ArrayList<String>,
        previousMainSorts: ArrayList<String>
    ) {
        val app = TodoApplication.app
        val manager = AppWidgetManager.getInstance(app)
        for (provider in ALL_WIDGET_PROVIDERS) {
            val ids = manager.getAppWidgetIds(ComponentName(app, provider))
            for (id in ids) {
                val prefs = app.getSharedPreferences(id.toString(), Context.MODE_PRIVATE)
                val widgetQuery = Query(prefs, luaModule = "widget$id")
                val widgetSorts = widgetQuery.getSort(TodoApplication.config.defaultSorts)
                // Only follow the main list when the widget used the same sort as
                // the main list before the drag; keep user-customised widget sorting.
                val update = OrderOps.sortUpdateForWidget(widgetSorts, previousMainSorts, sorts)
                if (update != null) {
                    widgetQuery.setSort(ArrayList(update))
                    widgetQuery.saveInPrefs(prefs)
                }
            }
        }
    }
}
