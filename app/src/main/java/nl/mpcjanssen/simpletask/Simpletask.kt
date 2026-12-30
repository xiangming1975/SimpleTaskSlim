/**
 * @author Mark Janssen
 * @author Vojtech Kral
 * *
 * @license http://www.gnu.org/licenses/gpl.html
 * *
 * @copyright 2009-2012 Todo.txt contributors (http://todotxt.com)
 * @copyright 2013- Mark Janssen
 * @copyright 2015 Vojtech Kral
 */

package nl.mpcjanssen.simpletask

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.app.SearchManager
import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.TypedArray
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.util.Log
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.widget.AdapterView.OnItemLongClickListener
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StyleableRes
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.GravityCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import hirondelle.date4j.DateTime
import nl.mpcjanssen.simpletask.adapters.FilterState
import nl.mpcjanssen.simpletask.adapters.FilterTriStateAdapter
import nl.mpcjanssen.simpletask.adapters.SavedFilterAdapter
import nl.mpcjanssen.simpletask.databinding.MainBinding
import nl.mpcjanssen.simpletask.remote.FileStore
import nl.mpcjanssen.simpletask.task.*
import nl.mpcjanssen.simpletask.util.*
import java.io.File
import java.util.*
import kotlin.collections.ArrayList
import kotlin.text.toInt
import android.R.id as androidId
import androidx.core.graphics.drawable.toDrawable

class Simpletask : ThemedNoActionBarActivity() {
    companion object {
        private const val REQUEST_PREFERENCES = 1
        private const val REQUEST_NOTIFICATIONS = 2

        val URI_BASE = Uri.fromParts("Simpletask", "", null)!!
        val URI_SEARCH = Uri.withAppendedPath(URI_BASE, "search")!!
        private const val TAG = "Simpletask"

        // Drawer side
        private const val SAVED_FILTER_DRAWER = GravityCompat.END
        private const val QUICK_FILTER_DRAWER = GravityCompat.START
    }

    private var options_menu: Menu? = null

    private var m_broadcastReceiver: BroadcastReceiver? = null
    private var localBroadcastManager: LocalBroadcastManager? = null
    lateinit var taskAdapter: TaskAdapter

    private var m_drawerToggle: ActionBarDrawerToggle? = null
    private var m_savedInstanceState: Bundle? = null
    private var scrollListener: ViewTreeObserver.OnScrollChangedListener? = null
    private lateinit var binding: MainBinding
    private lateinit var itemTouchHelper: ItemTouchHelper

    private val uiHandler = UiHandler()
    private val searchHandler = Handler(Looper.getMainLooper())
    private var pendingSearchText: String? = null
    private var pendingPinTasks: List<Task> = emptyList()
    private val pendingSearchRunnable = Runnable {
        val newText = pendingSearchText ?: return@Runnable
        pendingSearchText = null
        val query = TodoApplication.config.mainQuery
        query.search = newText
        TodoApplication.config.mainQuery = query
        uiHandler.forEvent(Event.FILTER_CHANGED)
    }

    private fun applySearchText(newText: String) {
        searchHandler.removeCallbacks(pendingSearchRunnable)
        pendingSearchText = null
        val query = TodoApplication.config.mainQuery
        query.search = newText
        TodoApplication.config.mainQuery = query
        uiHandler.forEvent(Event.FILTER_CHANGED)
    }

    private fun cancelPendingSearch() {
        searchHandler.removeCallbacks(pendingSearchRunnable)
        pendingSearchText = null
    }

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.i(TAG, "onCreate")
        m_savedInstanceState = savedInstanceState

        val intentFilter = IntentFilter()
        intentFilter.addAction(Constants.BROADCAST_ACTION_LOGOUT)
        intentFilter.addAction(Constants.BROADCAST_AUTH_FAILED)
        intentFilter.addAction(Constants.BROADCAST_TASKLIST_CHANGED)
        intentFilter.addAction(Constants.BROADCAST_SYNC_START)
        intentFilter.addAction(Constants.BROADCAST_THEME_CHANGED)
        intentFilter.addAction(Constants.BROADCAST_DATEBAR_SIZE_CHANGED)
        intentFilter.addAction(Constants.BROADCAST_MAIN_FONTSIZE_CHANGED)
        intentFilter.addAction(Constants.BROADCAST_SYNC_DONE)
        intentFilter.addAction(Constants.BROADCAST_STATE_INDICATOR)
        intentFilter.addAction(Constants.BROADCAST_HIGHLIGHT_SELECTION)

        taskAdapter = TaskAdapter(completeAction = {
            completeTasks(it)
            // Update the tri state checkbox
            handleMode(mapOf(Mode.SELECTION to { invalidateOptionsMenu() }))
        }, unCompleteAction = {
            uncompleteTasks(it)
            // Update the tri state checkbox
            handleMode(mapOf(Mode.SELECTION to { invalidateOptionsMenu() }))
        }, onClickAction = { task ->
            if (!TodoApplication.todoList.isDoneTask(task)) {
                if (TodoApplication.todoList.selectedTasks.isNotEmpty()) {
                    val newSelectedState = !TodoApplication.todoList.isSelected(task)
                    if (newSelectedState) {
                        TodoApplication.todoList.selectTasks(listOf(task))
                    } else {
                        TodoApplication.todoList.unSelectTasks(listOf(task))
                    }
                    invalidateOptionsMenu()
                } else {
                    editSingleTask(task)
                }
            }
        }, onLongClickAction = { task ->
            if (!TodoApplication.todoList.isSelected(task)) {
                TodoApplication.todoList.selectTasks(listOf(task))
            }
            invalidateOptionsMenu()
        }, startDragAction = { holder ->
            if (::itemTouchHelper.isInitialized) {
                itemTouchHelper.startDrag(holder)
            }
        })

        binding = MainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        itemTouchHelper = ItemTouchHelper(DragTasksCallback(taskAdapter))
        itemTouchHelper.attachToRecyclerView(listView)

        localBroadcastManager = TodoApplication.app.localBroadCastManager

        val broadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, receivedIntent: Intent) {
                if (receivedIntent.action == Constants.BROADCAST_TASKLIST_CHANGED) {
                    Log.i(TAG, "Tasklist changed, refiltering adapter")
                    taskAdapter.setFilteredTasks(this@Simpletask, TodoApplication.config.mainQuery)
                    runOnUiThread {
                        uiHandler.forEvent(Event.TASK_LIST_CHANGED)
                    }
                } else if (receivedIntent.action == Constants.BROADCAST_HIGHLIGHT_SELECTION) {
                    Log.i(TAG, "Highligh selection")
                    taskAdapter.notifyDataSetChanged()
                    invalidateOptionsMenu()
                } else if (receivedIntent.action == Constants.BROADCAST_SYNC_START) {
                    showListViewProgress(true)
                } else if (receivedIntent.action == Constants.BROADCAST_SYNC_DONE) {
                    showListViewProgress(false)
                } else if (receivedIntent.action == Constants.BROADCAST_STATE_INDICATOR) {
                    uiHandler.forEvent(Event.UPDATE_PENDING_CHANGES)
                } else if (receivedIntent.action == Constants.BROADCAST_MAIN_FONTSIZE_CHANGED) {
                    uiHandler.forEvent(Event.FONT_SIZE_CHANGED)
                } else if (receivedIntent.action == Constants.BROADCAST_THEME_CHANGED || receivedIntent.action == Constants.BROADCAST_DATEBAR_SIZE_CHANGED) {
                    recreate()
                } else if (receivedIntent.action == Constants.BROADCAST_AUTH_FAILED) {
                    startLogin()
                }
            }
        }

        localBroadcastManager!!.registerReceiver(broadcastReceiver, intentFilter)

        m_broadcastReceiver = broadcastReceiver
        setSupportActionBar(binding.mainActionbar)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleMode(mapOf(Mode.SAVED_FILTER_DRAWER to {
                    closeDrawer(SAVED_FILTER_DRAWER)
                }, Mode.QUICK_FILTER_DRAWER to {
                    closeDrawer(QUICK_FILTER_DRAWER)
                }, Mode.SELECTION to {
                    closeSelectionMode()
                }, Mode.MAIN to {
                    finish()
                }))
            }
        })

        // One-time initialization of the drawer toggle, layout manager and scroll listener.
        // handleIntent() runs on every onResume(), so doing this there leaked a new toggle and
        // scroll listener on every resume and reset the adapter.
        val drawerLayout = binding.drawerLayout
        m_drawerToggle = object : ActionBarDrawerToggle(
            this,
            drawerLayout,
            R.string.changelist,
            R.string.app_label,
        ) {
            override fun onDrawerClosed(view: View) {
                invalidateOptionsMenu()
            }

            override fun onDrawerOpened(drawerView: View) {
                invalidateOptionsMenu()
            }
        }
        drawerLayout.addDrawerListener(m_drawerToggle!!)
        supportActionBar?.let {
            it.setDisplayHomeAsUpEnabled(true)
            it.setHomeButtonEnabled(true)
            m_drawerToggle!!.isDrawerIndicatorEnabled = true
        }
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = taskAdapter
        scrollListener = ViewTreeObserver.OnScrollChangedListener {
            updateScrollPosition(listView)
        }
        listView.viewTreeObserver?.addOnScrollChangedListener(scrollListener)
        binding.fab.setOnClickListener { startAddTaskActivity() }

        // Replace drawables if the theme is dark
        if (TodoApplication.config.isDarkTheme || TodoApplication.config.isBlackTheme) {
            binding.actionbarClear.setImageResource(R.drawable.ic_close_white_24dp)
        }

        val versionCode = BuildConfig.VERSION_CODE
        if (TodoApplication.config.latestChangelogShown < versionCode) {
            showChangelogOverlay(this)
            TodoApplication.config.latestChangelogShown = versionCode
        } else if (!TodoApplication.config.rightDrawerDemonstrated) {
            TodoApplication.config.rightDrawerDemonstrated = true
            openSavedFilterDrawer()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        setIntent(intent)
        when {
            Intent.ACTION_SEARCH == intent.action -> {
                val currentIntent = getIntent()
                currentIntent.putExtra(
                    SearchManager.QUERY, intent.getStringExtra(SearchManager.QUERY)
                )
                setIntent(currentIntent)
                options_menu?.findItem(R.id.search)?.collapseActionView() ?: return
            }
            // Only change intent if it actually contains a applyFilter
            CalendarContract.ACTION_HANDLE_CUSTOM_EVENT == intent.action ->
                // Uri uri = Uri.parse(intent.getStringExtra(CalendarContract.EXTRA_CUSTOM_APP_URI));
                Log.w(TAG, "Not implemented search")
        }
        Log.i(TAG, "onNewIntent: $intent")
    }

    override fun onResume() {
        super.onResume()

        Log.i(TAG, "onResume")
        TodoApplication.todoList.reload(reason = "Main activity resume")
        Log.i(TAG, "onResume -> handleIntent")
        handleIntent()
        Log.i(TAG, "onResume <- handleIntent")
        uiHandler.forEvent(Event.RESUME)
    }

    override fun onSearchRequested(): Boolean {
        options_menu?.let {
            val searchMenuItem = it.findItem(R.id.search)
            searchMenuItem.expandActionView()
            return true
        }

        return false
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)

        // Sync the toggle state after onRestoreInstanceState has occurred.
        m_drawerToggle?.syncState()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        m_drawerToggle?.onConfigurationChanged(newConfig)
    }

    override fun onDestroy() {
        cancelPendingSearch()
        scrollListener?.let { listener ->
            if (listView.viewTreeObserver?.isAlive == true) {
                listView.viewTreeObserver?.removeOnScrollChangedListener(listener)
            }
        }
        scrollListener = null
        m_drawerToggle?.let { binding.drawerLayout.removeDrawerListener(it) }
        m_broadcastReceiver?.let {
            localBroadcastManager!!.unregisterReceiver(it)
        }
        super.onDestroy()
    }


    override fun onPause() {
        updateScrollPosition(listView)

        super.onPause()
    }

    private fun updateScrollPosition(view: RecyclerView) {
        (view.layoutManager as LinearLayoutManager?)?.let { manager ->
            val position = manager.findFirstVisibleItemPosition()
            val firstItemView = manager.findViewByPosition(position)
            val offset = firstItemView?.top ?: 0
            TodoApplication.config.lastScrollPosition = position
            TodoApplication.config.lastScrollOffset = offset
        }
    }

    private fun openLuaConfig() {
        val i = Intent(this, ScriptConfigScreen::class.java)
        startActivity(i)
    }

    private fun showHelp() {
        val i = Intent(this, HelpScreen::class.java)
        startActivity(i)
    }

    private fun closeSelectionMode() {
        TodoApplication.todoList.clearSelection()
        if (TodoApplication.config.hasKeepSelection) {
            // Refilter tasks to remove selected tasks which don't match the current filter
            uiHandler.forEvent(Event.FILTER_CHANGED)
        } else {
            uiHandler.forEvent(Event.CLEAR_SELECTION)
        }
    }

    private fun selectedTasksAsString(): String {
        val result = ArrayList<String>()
        TodoApplication.todoList.selectedTasks.forEach { task ->
            val luaTxt =
                Interpreter.onDisplayCallback(TodoApplication.config.mainQuery.luaModule, task)
            result.add(luaTxt ?: task.inFileFormat(TodoApplication.config.useUUIDs))
        }

        return join(result, "\n")
    }

    private fun selectAllTasks() {
        val selectedTasks =
            taskAdapter.visibleLines.filterNot(VisibleLine::header).map { it.task!! }
        TodoApplication.todoList.selectTasks(selectedTasks)
    }

    private fun handleIntent() {
        // Show search or applyFilter results
        val currentIntent = intent
        val query = when {
            Constants.INTENT_START_FILTER == currentIntent.action -> {
                Log.i(TAG, "handleIntent")
                currentIntent.extras?.let { extras ->
                    extras.keySet().map { Pair(it, extras[it]) }.forEach { (key, value) ->
                        val debugString = value?.let { v ->
                            "$v (${v.javaClass.name})"
                        } ?: "<null>"
                        Log.d(TAG, "$key $debugString")
                    }
                }

                val newQuery = Query(currentIntent, "mainui")
                TodoApplication.config.mainQuery = newQuery
                // Query is saved clear action from intent
                currentIntent.action = ""
                newQuery
            }

            Intent.ACTION_SEARCH == currentIntent.action || currentIntent.hasExtra(SearchManager.QUERY) -> {
                val searchQuery = currentIntent.getStringExtra(SearchManager.QUERY)
                if (!searchQuery.isNullOrEmpty()) {
                    val newQuery = TodoApplication.config.mainQuery
                    newQuery.search = searchQuery
                    TodoApplication.config.mainQuery = newQuery
                }
                currentIntent.action = ""
                currentIntent.removeExtra(SearchManager.QUERY)
                TodoApplication.config.mainQuery
            }

            else -> {
                // Set previous filters and sort
                Log.i(TAG, "handleIntent: from m_prefs state")
                TodoApplication.config.mainQuery
            }
        }

        val selectedTaskId = currentIntent.getStringExtra(Constants.INTENT_SELECTED_TASK_ID)
        if (selectedTaskId != null) {
            currentIntent.removeExtra(Constants.INTENT_SELECTED_TASK_ID)
            val selectedTask = TodoApplication.todoList.getTaskWithId(selectedTaskId)
            if (selectedTask != null) {
                TodoApplication.todoList.clearSelection()
                TodoApplication.todoList.selectTasks(listOf(selectedTask))
                val position = taskAdapter.getPosition(selectedTask)
                if (position >= 0) {
                    TodoApplication.config.lastScrollPosition = position
                    TodoApplication.config.lastScrollOffset = 0
                }
            }
        } else if (currentIntent.hasExtra(Constants.INTENT_SELECTED_TASK_LINE)) {
            Log.d(TAG, "Selection from intent")
            val position = currentIntent.getIntExtra(Constants.INTENT_SELECTED_TASK_LINE, -1)
            currentIntent.removeExtra(Constants.INTENT_SELECTED_TASK_LINE)
            if (position > -1) {
                val itemAtPosition = TodoApplication.todoList.getTaskAt(position)
                itemAtPosition?.let {
                    TodoApplication.todoList.clearSelection()
                    TodoApplication.todoList.selectTasks(listOf(itemAtPosition))
                    TodoApplication.config.lastScrollPosition = taskAdapter.getPosition(it)
                    TodoApplication.config.lastScrollOffset = 0
                }
            }
        }

        taskAdapter.setFilteredTasks(this, query)
    }

    private fun startLogin() {
        TodoApplication.app.startLogin(this)
    }

    private fun updateCompletionCheckboxState() {
        val cbItem = options_menu?.findItem(R.id.multicomplete_checkbox) ?: return
        val selectedTasks = TodoApplication.todoList.selectedTasks
        val count = selectedTasks.count()
        val completedCount = selectedTasks.count { it.isCompleted() }
        when (completedCount) {
            0 -> {
                cbItem.setIcon(R.drawable.ic_check_box_outline_blank_white_24dp)
                cbItem.setOnMenuItemClickListener { completeTasks(selectedTasks); true }
            }

            count -> {
                cbItem.setIcon(R.drawable.ic_check_box_white_24dp)
                cbItem.setOnMenuItemClickListener { uncompleteTasks(selectedTasks); true }
            }

            else -> {
                cbItem.setIcon(R.drawable.ic_indeterminate_check_box_white_24dp)
                cbItem.setOnMenuItemClickListener {
                    val popup = PopupMenu(this, binding.mainActionbar)
                    val menuInflater = popup.menuInflater
                    menuInflater.inflate(R.menu.completion_popup, popup.menu)
                    popup.show()
                    popup.setOnMenuItemClickListener popup@{ item ->
                        val menuId = item.itemId
                        when (menuId) {
                            R.id.complete -> completeTasks(selectedTasks)
                            R.id.uncomplete -> uncompleteTasks(selectedTasks)
                        }
                        return@popup true
                    }; true
                }
            }
        }
    }

    // @RequiresApi(Build.VERSION_CODES.M)
    @SuppressLint("Recycle")
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        Log.i(TAG, "Recreating options menu")
        this.options_menu = menu

        val inflater = menuInflater
        val toggle = m_drawerToggle ?: return super.onCreateOptionsMenu(menu)
        val actionBar = supportActionBar ?: return super.onCreateOptionsMenu(menu)
        handleMode(
            mapOf(Mode.SAVED_FILTER_DRAWER to {
                inflater.inflate(R.menu.nav_drawer, menu)
                setTitle(R.string.filter_saved_prompt)
                binding.fab.visibility = View.VISIBLE
                binding.selectionFab.visibility = View.GONE
                binding.toolbar.visibility = View.GONE
            }, Mode.QUICK_FILTER_DRAWER to {
                inflater.inflate(R.menu.filter_drawer, menu)
                setTitle(R.string.title_filter_drawer)
                binding.fab.visibility = View.VISIBLE
                binding.selectionFab.visibility = View.GONE
                binding.toolbar.visibility = View.GONE
            }, Mode.SELECTION to {
                val attrs: TypedArray = obtainStyledAttributes(
                    intArrayOf(android.R.attr.colorPrimaryDark)
                )
                val selectionColor = try {
                    attrs.getColor(0, ContextCompat.getColor(this, android.R.color.black))
                } finally {
                    attrs.recycle()
                }
                actionBar.setBackgroundDrawable(selectionColor.toDrawable())
                window.statusBarColor = selectionColor

                inflater.inflate(R.menu.task_context_actionbar, menu)
                title = "${TodoApplication.todoList.numSelected()} ${getString(R.string.selected)}"
                toggle.isDrawerIndicatorEnabled = false
                binding.fab.visibility = View.GONE
                // A single contextual toolbar is used in selection mode; keep the legacy
                // bottom toolbar hidden.
                binding.toolbar.visibility = View.GONE

                if (!TodoApplication.config.useListAndTagIcons) {
                    menu.findItem(R.id.update_lists)?.setIcon(R.drawable.ic_action_todotxt_lists)
                    menu.findItem(R.id.update_tags)?.setIcon(R.drawable.ic_action_todotxt_tags)
                }

                updateCompletionCheckboxState()

                binding.selectionFab.visibility = View.VISIBLE
                binding.selectionFab.setOnClickListener {
                    createCalendarAppointment(TodoApplication.todoList.selectedTasks)
                }
            }, Mode.MAIN to {
                @StyleableRes val primaryFixedColorAttrIdx = 0
                @StyleableRes val statusBarColorAttrIdx = 1

                val attrs: TypedArray = obtainStyledAttributes(
                    intArrayOf(
                        android.R.attr.colorPrimary,
                        android.R.attr.statusBarColor
                    )
                )
                try {
                    val actionBarBackgroundColor = attrs.getColor(
                        primaryFixedColorAttrIdx,
                        ContextCompat.getColor(this, android.R.color.black)
                    )
                    supportActionBar?.setBackgroundDrawable(actionBarBackgroundColor.toDrawable())

                    val windowStatusBarColor = attrs.getColor(
                        statusBarColorAttrIdx,
                        ContextCompat.getColor(this, android.R.color.black)
                    )
                    window.statusBarColor = windowStatusBarColor
                } finally {
                    attrs.recycle()
                }

                inflater.inflate(R.menu.main, menu)
                if (!resources.getBoolean(R.bool.has_lua)) {
                    menu.findItem(R.id.open_lua)?.isVisible = false
                }
                menu.findItem(R.id.show_completed_tasks)?.apply {
                    isCheckable = true
                    isChecked = TodoApplication.config.showCompletedTasks
                }

                populateSearch(menu)

                if (TodoApplication.config.showTodoPath) {
                    title = TodoApplication.config.todoFile.canonicalPath.replace(
                        "([^/])[^/]*/".toRegex(), "$1/"
                    )
                } else {
                    setTitle(R.string.app_label)
                }

                toggle.isDrawerIndicatorEnabled = true

                binding.fab.visibility = View.VISIBLE
                binding.selectionFab.visibility = View.GONE
                binding.toolbar.visibility = View.GONE

                true
            })
        )

        return true
    }

    /**
     * isDrawerOpen only returns true only if m_drawerLayout != null, so
     * if this returns either _DRAWER, m_drawerLayout!!. calls are safe to make
     */
    private fun handleMode(actions: Map<Mode, () -> Any?>) {
        Log.d(TAG, "Handle mode")
        runOnUiThread {
            when {
                isDrawerOpen(SAVED_FILTER_DRAWER) -> actions[Mode.SAVED_FILTER_DRAWER]?.invoke()
                isDrawerOpen(QUICK_FILTER_DRAWER) -> actions[Mode.QUICK_FILTER_DRAWER]?.invoke()
                TodoApplication.todoList.selectedTasks.isNotEmpty() -> actions[Mode.SELECTION]?.invoke()
                else -> actions[Mode.MAIN]?.invoke()
            }
        }
    }

    private fun isDrawerOpen(drawer: Int): Boolean {
        return binding.drawerLayout.isDrawerOpen(drawer)
    }

    private fun closeDrawer(drawer: Int) {
        binding.drawerLayout.closeDrawer(drawer)
    }

    private fun openSavedFilterDrawer() {
        closeDrawer(QUICK_FILTER_DRAWER)
        if (!isDrawerOpen(SAVED_FILTER_DRAWER)) {
            binding.drawerLayout.openDrawer(SAVED_FILTER_DRAWER)
        }
    }

    private fun populateSearch(menu: Menu?) {
        if (menu == null) {
            return
        }

        val searchManager = getSystemService(SEARCH_SERVICE) as SearchManager
        val searchMenu = menu.findItem(R.id.search)

        val searchView = searchMenu.actionView as SearchView
        searchView.setSearchableInfo(searchManager.getSearchableInfo(componentName))
        val activeTextSearch = TodoApplication.config.mainQuery.search
        if (!activeTextSearch.isNullOrEmpty()) {
            searchView.setQuery(activeTextSearch, false)
            searchView.isActivated = true
        }
        searchView.setIconifiedByDefault(false)
        searchMenu.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                // Do something when collapsed
                // Return true to collapse action view
                return true
            }

            override fun onMenuItemActionExpand(item: MenuItem): Boolean {
                // Get focus
                item.actionView?.requestFocus()

                // Get input method
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.toggleSoftInput(0, InputMethodManager.HIDE_NOT_ALWAYS)

                // Return true to expand action view
                return true
            }
        })

        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            var m_ignoreSearchChangeCallback: Boolean = false

            override fun onQueryTextSubmit(query: String): Boolean {
                // Stupid searchView code will call onQueryTextChange callback
                // When the actionView collapse and the textView is reset
                // ugly global hack around this
                m_ignoreSearchChangeCallback = true
                applySearchText(query)
                menu.findItem(R.id.search).collapseActionView()
                m_ignoreSearchChangeCallback = false

                return true
            }

            override fun onQueryTextChange(newText: String): Boolean {
                if (!m_ignoreSearchChangeCallback) {
                    // Debounce typing so filtering does not restart on every keystroke.
                    pendingSearchText = newText
                    searchHandler.removeCallbacks(pendingSearchRunnable)
                    searchHandler.postDelayed(pendingSearchRunnable, 200L)
                }

                return true
            }
        })
    }

    private fun prioritizeTasks(tasks: List<Task>) {
        if (tasks.isEmpty()) {
            return
        }

        val priorityArr = Priority.codes.toTypedArray()
        val first = tasks[0].priority.code
        val priorityIdx = if (tasks.all { it.priority.code == first }) {
            priorityArr.indexOf(first)
        } else {
            0
        }

        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.select_priority)
        builder.setSingleChoiceItems(priorityArr, priorityIdx) { dialog, which ->
            dialog.dismiss()
            val priority = Priority.toPriority(priorityArr[which])
            TodoApplication.todoList.prioritize(tasks, priority)
            TodoApplication.todoList.notifyTasklistChanged(TodoApplication.config.todoFile, true)
        }
        builder.show()
    }

    private fun completeTasks(task: Task) {
        val tasks = ArrayList<Task>()
        tasks.add(task)
        completeTasks(tasks)
    }

    private fun completeTasks(tasks: List<Task>) {
        val originalPriorities = tasks.associateWith { it.priority }
        val recurrenceExtras = TodoApplication.todoList.completeAndArchive(
            tasks, TodoApplication.config.hasKeepPrio, TodoApplication.config.hasAppendAtEnd
        )
        if (tasks.isNotEmpty()) {
            Snackbar.make(binding.root, R.string.task_completed, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo) {
                    TodoApplication.todoList.undoComplete(
                        tasks, recurrenceExtras, originalPriorities
                    )
                }
                .show()
        }
    }

    private fun uncompleteTasks(task: Task) {
        val tasks = ArrayList<Task>()
        tasks.add(task)
        uncompleteTasks(tasks)
    }

    private fun uncompleteTasks(tasks: List<Task>) {
        TodoApplication.todoList.uncomplete(tasks)
        TodoApplication.todoList.notifyTasklistChanged(TodoApplication.config.todoFile, true)
    }

    private fun deferTasks(tasks: List<Task>, dateType: DateType) {
        var titleId = R.string.defer_due
        if (dateType === DateType.THRESHOLD) {
            titleId = R.string.defer_threshold
        }
        val d = createDeferDialog(this, titleId, object : InputDialogListener {
            // Suppress showCalendar deprecation message. It works fine on older devices
            // and newer devices don't really have an alternative
            @Suppress("DEPRECATION")
            override fun onClick(input: String) {
                if (input == "pick") {
                    val today = DateTime.today(TimeZone.getDefault())

                    val dialog = DatePickerDialog(this@Simpletask, { _, year, month, day ->
                        var startMonth = month
                        startMonth++
                        val date = DateTime.forDateOnly(year, startMonth, day)
                        TodoApplication.todoList.defer(
                            date.format(Constants.DATE_FORMAT), tasks, dateType
                        )
                        TodoApplication.todoList.notifyTasklistChanged(
                            TodoApplication.config.todoFile, true
                        )
                    }, today.year!!, today.month!! - 1, today.day!!)

                    val showCalendar = TodoApplication.config.showCalendar
                    dialog.datePicker.calendarViewShown = showCalendar
                    dialog.datePicker.spinnersShown = !showCalendar

                    dialog.show()
                } else {
                    TodoApplication.todoList.defer(input, tasks, dateType)
                    TodoApplication.todoList.notifyTasklistChanged(
                        TodoApplication.config.todoFile, true
                    )
                }
            }
        })
        d.show()
    }

    private fun deleteTasks(tasks: List<Task>) {
        val numTasks = tasks.size
        val title =
            getString(R.string.delete_task_title).replaceFirst(Regex("%s"), numTasks.toString())
        val delete = DialogInterface.OnClickListener { _, _ ->
            TodoApplication.todoList.removeAll(tasks)
            TodoApplication.todoList.notifyTasklistChanged(TodoApplication.config.todoFile, true)
            invalidateOptionsMenu()
            Snackbar.make(binding.root, R.string.task_deleted, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo) {
                    TodoApplication.todoList.add(tasks, TodoApplication.config.hasAppendAtEnd)
                    TodoApplication.todoList.notifyTasklistChanged(
                        TodoApplication.config.todoFile, true
                    )
                    invalidateOptionsMenu()
                }
                .show()
        }
        showConfirmationDialog(this, R.string.delete_task_message, delete, title)
    }

    // @RequiresApi(Build.VERSION_CODES.M)
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        Log.i(TAG, "onMenuItemSelected: " + item.itemId)
        val checkedTasks = TodoApplication.todoList.selectedTasks
        when (item.itemId) {
            androidId.home -> {
                handleMode(
                    mapOf(Mode.SAVED_FILTER_DRAWER to { closeDrawer(SAVED_FILTER_DRAWER) },
                        Mode.QUICK_FILTER_DRAWER to { closeDrawer(QUICK_FILTER_DRAWER) },
                        Mode.SELECTION to { closeSelectionMode() },
                        Mode.MAIN to { m_drawerToggle?.onOptionsItemSelected(item) })
                )
                return true
            }

            R.id.search -> {
            }

            R.id.preferences -> startPreferencesActivity()
            R.id.filter -> startFilterActivity()
            R.id.context_delete -> deleteTasks(checkedTasks)
            R.id.context_select_all -> selectAllTasks()
            R.id.share -> {
                val shareText = TodoApplication.todoList.fileFormat
                shareText(this@Simpletask, "Simpletask list", shareText)
            }

            R.id.context_share -> {
                val shareText = selectedTasksAsString()
                shareText(this@Simpletask, "Simpletask tasks", shareText)
            }

            R.id.help -> showHelp()
            R.id.open_lua -> if (resources.getBoolean(R.bool.has_lua)) openLuaConfig()
            R.id.sync -> {
                broadcastFileSync(TodoApplication.app.localBroadCastManager)
            }

            R.id.show_completed_tasks -> {
                TodoApplication.config.showCompletedTasks = !TodoApplication.config.showCompletedTasks
                if (TodoApplication.config.showCompletedTasks) {
                    TodoApplication.todoList.loadDoneTasks()
                } else {
                    TodoApplication.todoList.clearDoneTasks()
                }
                invalidateOptionsMenu()
                uiHandler.forEvent(Event.FILTER_CHANGED)
            }
            R.id.show_filter_drawer -> openSavedFilterDrawer()
            R.id.open_file -> TodoApplication.app.browseForNewFile(this)
            R.id.btn_filter_add -> onAddFilterClick()
            R.id.clear_filter -> clearFilter()
            R.id.update -> startAddTaskActivity()
            R.id.defer_due -> deferTasks(checkedTasks, DateType.DUE)
            R.id.defer_threshold -> deferTasks(checkedTasks, DateType.THRESHOLD)
            R.id.priority -> prioritizeTasks(checkedTasks)
            R.id.update_lists -> updateLists(checkedTasks)
            R.id.update_tags -> updateTags(checkedTasks)
            R.id.pin_notification -> pinNotification(checkedTasks)
            R.id.menu_export_filter_export -> {
                FileStoreActionQueue.add("Exporting filters") {
                    try {
                        val filename = if (FileStore.isEncrypted) "saved_filters.txt.jenc"
                        else "saved_filters.txt"
                        QueryStore.exportFilters(
                            File(
                                TodoApplication.config.todoFile.parentFile, filename
                            )
                        )
                        showToastShort(this, R.string.saved_filters_exported)
                    } catch (e: Exception) {
                        Log.e(TAG, "Export filters failed", e)
                        showToastLong(this, "Error exporting filters")
                    }
                }
            }

            R.id.menu_export_filter_import -> {
                FileStoreActionQueue.add("Importing filters") {
                    val filename = if (FileStore.isEncrypted) {
                        "saved_filters.txt.jenc"
                    } else {
                        "saved_filters.txt"
                    }

                    val importFile = File(TodoApplication.config.todoFile.parentFile, filename)
                    try {
                        QueryStore.importFilters(importFile)
                        showToastShort(this, R.string.saved_filters_imported)
                        uiHandler.forEvent(Event.SAVED_FILTERS_IMPORTED)

                    } catch (e: Exception) {
                        // Need to catch generic exception because Dropbox errors don't inherit from IOException
                        Log.e(TAG, "Import filters, cant read file $importFile", e)
                        showToastLong(this, "Error reading file $importFile")
                    }
                }
            }

            else -> return super.onOptionsItemSelected(item)
        }

        return true
    }

    private fun createCalendarAppointment(checkedTasks: List<Task>) {
        if (checkedTasks.isEmpty()) {
            return
        }

        var calendarTitle = getString(R.string.calendar_title)
        var calendarDescription = ""

        if (checkedTasks.size == 1) {
            // Set the task as title
            val task = checkedTasks[0]
            val luaTxt =
                Interpreter.onDisplayCallback(TodoApplication.config.mainQuery.luaModule, task)
            calendarTitle = luaTxt ?: task.text
        } else {
            // Set the tasks as description
            calendarDescription = selectedTasksAsString()
        }

        // Use a local Intent here. Assigning to the Activity `intent` property would
        // overwrite Simpletask's own launch intent.
        val calendarIntent = Intent(Intent.ACTION_EDIT).apply {
            type = Constants.ANDROID_EVENT
            putExtra(Events.TITLE, calendarTitle)
            putExtra(Events.DESCRIPTION, calendarDescription)
        }

        // Explicitly set start and end date/time.
        // Some calendar providers need this.
        val dueDate = checkedTasks.getOrNull(0)?.dueDate
        val calDate = if (checkedTasks.size == 1 && dueDate != null) {
            try {
                val year = dueDate.substring(0, 4).toInt()
                val month = dueDate.substring(5, 7).toInt() - 1
                val day = dueDate.substring(8, 10).toInt()
                GregorianCalendar(year, month, day)
            } catch (e: Exception) {
                Log.w(TAG, "Invalid due date for calendar appointment: $dueDate", e)
                GregorianCalendar()
            }
        } else {
            GregorianCalendar()
        }

        calendarIntent.putExtra(
            CalendarContract.EXTRA_EVENT_BEGIN_TIME, calDate.timeInMillis
        )
        calendarIntent.putExtra(
            CalendarContract.EXTRA_EVENT_END_TIME, calDate.timeInMillis + 60 * 60 * 1000
        )

        try {
            startActivity(calendarIntent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No calendar app available", e)
            showToastLong(applicationContext, "No calendar app available")
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar app access denied", e)
            showToastLong(applicationContext, "Calendar app access denied")
        }
    }

    private fun startAddTaskActivity() {
        Log.i(TAG, "Starting addTask activity")
        TodoApplication.todoList.editTasks(
            this, TodoApplication.todoList.selectedTasks, TodoApplication.config.mainQuery.prefill
        )
    }

    private fun editSingleTask(task: Task) {
        if (TodoApplication.todoList.isDoneTask(task)) return
        TodoApplication.todoList.editTasks(this, listOf(task), "")
    }

    private fun startPreferencesActivity() {
        val settingsActivity = Intent(
            baseContext, Preferences::class.java
        )
        startActivityForResult(settingsActivity, REQUEST_PREFERENCES)
    }

    /**
     * Handle clear applyFilter click *
     */
    @Suppress("unused")
    fun onClearClick(@Suppress("UNUSED_PARAMETER") v: View) = clearFilter()

    /**
     * Handle add applyFilter click *
     */
    fun onAddFilterClick() {
        val alert = AlertDialog.Builder(this)

        alert.setTitle(R.string.save_filter)
        alert.setMessage(R.string.save_filter_message)

        // Set an EditText view to get user input
        val input = EditText(this)
        alert.setView(input)
        input.setText(TodoApplication.config.mainQuery.proposedName)

        alert.setPositiveButton("Ok") { _, _ ->
            val value = input.text?.toString()?.takeIf { it.isNotBlank() }
            value?.let {
                QueryStore.save(TodoApplication.config.mainQuery, it)
                uiHandler.forEvent(Event.SAVED_FILTER_ADDED)
            }
            value ?: showToastShort(applicationContext, R.string.filter_name_empty)
        }
        alert.setNegativeButton("Cancel") { _, _ -> }

        alert.show()
    }

    private fun clearFilter() {
        cancelPendingSearch()
        TodoApplication.config.mainQuery = TodoApplication.config.mainQuery.clear()
        intent = TodoApplication.config.mainQuery.saveInIntent(intent)
        uiHandler.forEvent(Event.CLEAR_FILTER)
    }

    fun createFilterShortcut(namedQuery: NamedQuery) {
        val target = Intent(Constants.INTENT_START_FILTER)
        namedQuery.query.saveInIntentTrusted(target)
        createShortcut(this, "simpletaskLauncher", namedQuery.name, R.mipmap.ic_launcher, target)
    }

    private fun deleteSavedQuery(id: String) {
        showConfirmationDialog(
            this,
            R.string.delete_filter_message,
            DialogInterface.OnClickListener { _, _ ->
                QueryStore.delete(id)
                uiHandler.forEvent(Event.SAVED_FILTER_DELETED)
            },
            getString(R.string.delete_filter_title)
        )
    }

    private fun updateSavedQuery(oldQuery: NamedQuery, newQuery: Query) {
        QueryStore.save(newQuery, oldQuery.name)
        uiHandler.forEvent(Event.SAVED_FILTER_UPDATED)
    }

    private fun renameSavedQuery(id: String) {
        val squery = QueryStore.get(id)
        val alert = AlertDialog.Builder(this)

        alert.setTitle(R.string.rename_filter)
        alert.setMessage(R.string.rename_filter_message)

        // Set an EditText view to get user input
        val input = EditText(this)
        alert.setView(input)
        input.setText(squery.name)

        alert.setPositiveButton("Ok") { _, _ ->
            val value = input.text?.toString()?.takeIf { it.isNotBlank() }
            value?.let {
                QueryStore.rename(squery, it)
                uiHandler.forEvent(Event.SAVED_FILTER_RENAMED)
            } ?: showToastShort(applicationContext, R.string.filter_name_empty)
        }
        alert.setNegativeButton("Cancel") { _, _ -> }

        alert.show()
    }

    fun startFilterActivity() {
        val i = Intent(this, FilterActivity::class.java)
        TodoApplication.config.mainQuery.saveInIntentTrusted(i)
        startActivity(i)
    }

    val listView: RecyclerView
        get() {
            val lv = binding.list
            return lv
        }

    fun showListViewProgress(show: Boolean) {
        runOnUiThread {
            if (show) {
                binding.syncProgress.visibility = View.VISIBLE
            } else {
                binding.syncProgress.visibility = View.GONE
            }
        }
    }

    private fun updateLists(checkedTasks: List<Task>) {
        updateItemsDialog(
            TodoApplication.config.listTerm,
            checkedTasks,
            TodoApplication.todoList.contexts,
            Task::lists,
            Task::addList,
            Task::removeList
        ) {
            TodoApplication.todoList.notifyTasklistChanged(TodoApplication.config.todoFile, true)
        }
    }

    private fun updateTags(checkedTasks: List<Task>) {
        updateItemsDialog(
            TodoApplication.config.tagTerm,
            checkedTasks,
            TodoApplication.todoList.projects,
            Task::tags,
            Task::addTag,
            Task::removeTag
        ) {
            TodoApplication.todoList.notifyTasklistChanged(TodoApplication.config.todoFile, true)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS) {
            val tasks = pendingPinTasks
            pendingPinTasks = emptyList()
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (tasks.isNotEmpty()) pinNotification(tasks)
            } else {
                showToastLong(this, R.string.notification_permission_denied)
            }
        }
    }

    private fun pinNotification(checkedTasks: List<Task>) {
        if (checkedTasks.isEmpty()) return
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                pendingPinTasks = checkedTasks
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS
                )
            } else {
                showToastLong(this, R.string.notification_permission_required)
            }
            return
        }

        for (task in checkedTasks) {
            val taskIdHash = task.id.hashCode()
            val editTaskIntent = Intent(this, AddTask::class.java).let {
                it.putExtra(Constants.EXTRA_TASK_ID, task.id)
                PendingIntent.getActivity(this, taskIdHash, it, PendingIntent.FLAG_IMMUTABLE)
            }
            val markDoneIntent = Intent(this, MarkTaskDone::class.java).let {
                it.putExtra(Constants.EXTRA_TASK_ID, task.id)
                PendingIntent.getService(this, taskIdHash, it, PendingIntent.FLAG_IMMUTABLE)
            }
            val builder = NotificationCompat.Builder(this, Constants.NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_done_white_24dp).setContentTitle(task.text)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT).setContentIntent(editTaskIntent)
                .addAction(R.drawable.ic_done_white_24dp, getString(R.string.done), markDoneIntent)
                .addExtras(Bundle().apply { putString(Constants.EXTRA_TASK_ID, task.id) })

            with(NotificationManagerCompat.from(this)) {
                notify(taskIdHash, builder.build())
            }
        }

        if (!TodoApplication.config.hasKeepSelection) {
            TodoApplication.todoList.clearSelection()
            invalidateOptionsMenu()
        }
    }

    private inner class UiHandler() {
        fun forEvent(event: Event) {
            val tag = "Event"
            Log.d(tag, "update UI for event ${event.name}")

            runOnUiThread {
                when (event) {
                    Event.SAVED_FILTER_ITEM_CLICK -> {
                        updateTaskList(TodoApplication.config.mainQuery) {
                            updateFilterBar()
                            updateQuickFilterDrawer()
                        }
                    }

                    Event.QUICK_FILTER_ITEM_CLICK, Event.CLEAR_FILTER -> {
                        updateTaskList(TodoApplication.config.mainQuery) {
                            updateFilterBar()
                            updateQuickFilterDrawer()
                        }
                    }

                    Event.SAVED_FILTER_ADDED, Event.SAVED_FILTER_RENAMED, Event.SAVED_FILTER_UPDATED, Event.SAVED_FILTER_DELETED, Event.SAVED_FILTERS_IMPORTED -> {
                        updateSavedFilterDrawer()
                    }

                    Event.TASK_LIST_CHANGED -> {
                        updateTaskList(TodoApplication.config.mainQuery) {
                            updateFilterBar()
                            updateQuickFilterDrawer()
                            updateCompletionCheckboxState()
                        }
                    }

                    Event.FILTER_CHANGED -> {
                        updateTaskList(TodoApplication.config.mainQuery) {
                            updateFilterBar()
                            updateQuickFilterDrawer()
                        }
                    }

                    Event.RESUME -> {
                        updateFilterBar()
                        updateSavedFilterDrawer()
                        updateQuickFilterDrawer()
                        updateConnectivityIndicator()
                    }

                    Event.FONT_SIZE_CHANGED -> {
                        updateTaskList(TodoApplication.config.mainQuery) {
                            updateFilterBar()
                            updateQuickFilterDrawer()
                        }
                    }

                    Event.UPDATE_PENDING_CHANGES -> {
                        updateConnectivityIndicator()
                    }

                    Event.CLEAR_SELECTION -> {
                        invalidateOptionsMenu()
                    }
                }
            }
        }

        private fun dp(value: Int): Int {
            return (value * this@Simpletask.resources.displayMetrics.density).toInt()
        }

        private fun addFilterChip(
            label: String,
            removable: Boolean = true,
            onRemove: (() -> Unit)? = null
        ) {
            val chip = TextView(this@Simpletask)
            chip.text = if (removable) "$label  ×" else label
            chip.textSize = 13f
            chip.setTextColor(ContextCompat.getColor(this@Simpletask, R.color.white))
            chip.setBackgroundResource(R.drawable.bg_filter_chip)
            chip.setPadding(dp(10), dp(4), dp(10), dp(4))
            chip.isSingleLine = true
            if (removable) {
                chip.contentDescription = getString(R.string.remove_filter) + ": " + label
                chip.setOnClickListener { onRemove?.invoke() }
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = dp(6)
            chip.layoutParams = params
            binding.filterChips.addView(chip)
        }

        private fun changeQuery(mutator: (Query) -> Unit) {
            val query = TodoApplication.config.mainQuery
            mutator(query)
            TodoApplication.config.mainQuery = query
            forEvent(Event.FILTER_CHANGED)
        }

        private fun updateFilterBar() {
            binding.filterChips.removeAllViews()
            val query = TodoApplication.config.mainQuery
            if (!query.hasFilter()) {
                binding.actionbar.visibility = View.GONE
                return
            }
            binding.actionbar.visibility = View.VISIBLE
            Log.d(TAG, "Update applyFilter bar")

            addFilterChip(
                "${taskAdapter.countVisibleTasks}/${taskAdapter.countTotalTasks}",
                removable = false
            )
            query.contexts.toList().forEach { context ->
                val label = if (query.contextsNot) "!@$context" else "@$context"
                addFilterChip(label) {
                    changeQuery { q ->
                        q.contexts.remove(context)
                        if (q.contexts.isEmpty()) q.contextsNot = false
                    }
                }
            }
            query.contextsExclude.toList().forEach { context ->
                addFilterChip("!@$context") {
                    changeQuery { q -> q.contextsExclude.remove(context) }
                }
            }
            query.projects.toList().forEach { project ->
                val label = if (query.projectsNot) "!+$project" else "+$project"
                addFilterChip(label) {
                    changeQuery { q ->
                        q.projects.remove(project)
                        if (q.projects.isEmpty()) q.projectsNot = false
                    }
                }
            }
            query.projectsExclude.toList().forEach { project ->
                addFilterChip("!+$project") {
                    changeQuery { q -> q.projectsExclude.remove(project) }
                }
            }
            query.priorities.toList().forEach { priority ->
                val label = if (priority == Priority.NONE) "-" else "P${priority.code}"
                addFilterChip(label) {
                    changeQuery { q -> q.priorities.remove(priority) }
                }
            }
            query.search?.takeIf { it.isNotEmpty() }?.let { search ->
                addFilterChip("${getString(R.string.search)}: $search") {
                    changeQuery { q -> q.search = null }
                }
            }
            if (query.useScript || !query.script.isNullOrEmpty()) {
                addFilterChip(getString(R.string.script)) {
                    changeQuery { q ->
                        q.useScript = false
                        q.script = null
                        q.scriptTestTask = null
                    }
                }
            }
            if (query.hideCompleted) {
                addFilterChip(getString(R.string.filter_chip_hide_completed)) {
                    changeQuery { q -> q.hideCompleted = false }
                }
            }
            if (query.hideFuture) {
                addFilterChip(getString(R.string.filter_chip_hide_future)) {
                    changeQuery { q -> q.hideFuture = false }
                }
            }
            if (!query.hideHidden) {
                addFilterChip(getString(R.string.filter_chip_show_hidden)) {
                    changeQuery { q -> q.hideHidden = true }
                }
            }
            if (query.hideLists) {
                addFilterChip(getString(R.string.filter_chip_hide_lists)) {
                    changeQuery { q -> q.hideLists = false }
                }
            }
            if (query.hideTags) {
                addFilterChip(getString(R.string.filter_chip_hide_tags)) {
                    changeQuery { q -> q.hideTags = false }
                }
            }
            if (query.hideCreateDate) {
                addFilterChip(getString(R.string.filter_chip_hide_create_date)) {
                    changeQuery { q -> q.hideCreateDate = false }
                }
            }
            if (query.createIsThreshold) {
                addFilterChip(getString(R.string.filter_chip_create_is_threshold)) {
                    changeQuery { q -> q.createIsThreshold = false }
                }
            }
        }

        private fun updateSavedFilterDrawer() {
            val idQueryPairs =
                QueryStore.ids().mapTo(mutableListOf()) { Pair(it, QueryStore.get(it)) }
            val hasQueries = !idQueryPairs.isEmpty()
            val queries = idQueryPairs.sortedBy { it.second.name }
            val activeFilter = TodoApplication.config.mainQuery
            val activeFilterJson = activeFilter.saveInJSON().toString(2)
            val names = if (hasQueries) {
                queries.map { entry ->
                    if (entry.second.query.saveInJSON().toString(2) == activeFilterJson) {
                        "✓ ${entry.second.name}"
                    } else {
                        entry.second.name
                    }
                }
            } else {
                val result = ArrayList<String>()
                result.add(getString(R.string.nav_drawer_hint))
                result
            }

            if (hasQueries) {
                binding.navDrawer.adapter = SavedFilterAdapter(
                    layoutInflater, names
                ) { position, anchor ->
                    showSavedFilterMenu(queries, position, anchor)
                }
                binding.navDrawer.choiceMode = AbsListView.CHOICE_MODE_NONE
                binding.navDrawer.isLongClickable = true
                binding.navDrawer.onItemClickListener =
                    AdapterView.OnItemClickListener { _, _, position, _ ->
                        applySavedFilter(queries, position)
                    }
                binding.navDrawer.onItemLongClickListener =
                    OnItemLongClickListener { _, view, position, _ ->
                        showSavedFilterMenu(queries, position, view)
                        true
                    }
            } else {
                binding.navDrawer.adapter =
                    ArrayAdapter(this@Simpletask, R.layout.drawer_list_item, names)
                // Do not keep click listeners from the last non-empty saved-filter list:
                // they capture an old `queries` list and would apply a deleted filter.
                binding.navDrawer.onItemClickListener = null
                binding.navDrawer.onItemLongClickListener = null
            }
        }

        private fun applySavedFilter(
            queries: List<Pair<String, NamedQuery>>,
            position: Int
        ) {
            queries.getOrNull(position)?.let {
                val query = it.second.query
                intent = query.saveInIntentTrusted(intent)
                TodoApplication.config.mainQuery = query
                if (!TodoApplication.config.hasKeepSelection) {
                    TodoApplication.todoList.clearSelection()
                }
                taskAdapter.setFilteredTasks(this@Simpletask, query)
                closeDrawer(SAVED_FILTER_DRAWER)
                updateQuickFilterDrawer()
            }
        }

        private fun showSavedFilterMenu(
            queries: List<Pair<String, NamedQuery>>,
            position: Int,
            anchor: View
        ) {
            val query = queries.getOrNull(position) ?: return
            val popupMenu = PopupMenu(this@Simpletask, anchor)
            popupMenu.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menu_saved_filter_delete -> deleteSavedQuery(query.first)
                    R.id.menu_saved_filter_shortcut -> createFilterShortcut(query.second)
                    R.id.menu_saved_filter_rename -> renameSavedQuery(query.first)
                    R.id.menu_saved_filter_update -> updateSavedQuery(
                        query.second, TodoApplication.config.mainQuery
                    )
                }
                true
            }
            val inflater = popupMenu.menuInflater
            inflater.inflate(R.menu.saved_filter, popupMenu.menu)
            popupMenu.show()
        }

        private fun updateTaskList(query: Query, afterOnUi: () -> Unit) {
            runOnMainThread {
                taskAdapter.setFilteredTasks(this@Simpletask, query)
                runOnUiThread(afterOnUi)
            }
        }

        private fun updateQuickFilterDrawer() {
            updateFilterBar()

            val savedPosition = binding.filterDrawer.firstVisiblePosition
            val savedOffset = binding.filterDrawer.getChildAt(0)?.top ?: 0

            val decoratedContexts = alfaSort(
                TodoApplication.todoList.contexts,
                TodoApplication.config.sortCaseSensitive,
                prefix = "-"
            ).map { "@$it" }
            val decoratedProjects = alfaSort(
                TodoApplication.todoList.projects,
                TodoApplication.config.sortCaseSensitive,
                prefix = "-"
            ).map { "+$it" }
            val query = TodoApplication.config.mainQuery
            val initialStates = HashMap<String, FilterState>()
            decoratedContexts.forEach { item ->
                val value = item.substring(1)
                initialStates[item] = when {
                    query.contexts.contains(value) -> FilterState.INCLUDE
                    query.contextsExclude.contains(value) -> FilterState.EXCLUDE
                    else -> FilterState.NONE
                }
            }
            decoratedProjects.forEach { item ->
                val value = item.substring(1)
                initialStates[item] = when {
                    query.projects.contains(value) -> FilterState.INCLUDE
                    query.projectsExclude.contains(value) -> FilterState.EXCLUDE
                    else -> FilterState.NONE
                }
            }
            val drawerAdapter = FilterTriStateAdapter(
                layoutInflater,
                TodoApplication.config.listTerm,
                decoratedContexts,
                TodoApplication.config.tagTerm,
                decoratedProjects,
                initialStates
            )

            binding.filterDrawer.adapter = drawerAdapter
            binding.filterDrawer.choiceMode = AbsListView.CHOICE_MODE_NONE
            binding.filterDrawer.onItemClickListener = DrawerItemClickListener()
            if (savedPosition > 0 || savedOffset != 0) {
                binding.filterDrawer.setSelectionFromTop(savedPosition, savedOffset)
            }
        }

        private fun updateConnectivityIndicator() {
            // Show connectivity status indicator
            // Red -> changes pending
            // Yellow -> offline
            if (TodoApplication.config.changesPending) {
                binding.pendingchanges.visibility = View.VISIBLE
                binding.offline.visibility = View.GONE
            } else if (!FileStore.isOnline) {
                binding.pendingchanges.visibility = View.GONE
                binding.offline.visibility = View.VISIBLE
            } else {
                binding.pendingchanges.visibility = View.GONE
                binding.offline.visibility = View.GONE
            }
        }
    }

    private inner class DrawerItemClickListener : AdapterView.OnItemClickListener {
        override fun onItemClick(
            parent: AdapterView<*>, view: View, position: Int, id: Long
        ) {
            val adapter = parent.adapter as? FilterTriStateAdapter ?: return
            val (item, state) = adapter.cycleState(position) ?: return
            val query = TodoApplication.config.mainQuery
            val value = item.substring(1)
            val isContext = item.startsWith("@")
            val includeList = if (isContext) query.contexts else query.projects
            val excludeList = if (isContext) query.contextsExclude else query.projectsExclude
            includeList.remove(value)
            excludeList.remove(value)
            when (state) {
                FilterState.INCLUDE -> includeList.add(value)
                FilterState.EXCLUDE -> excludeList.add(value)
                FilterState.NONE -> {
                }
            }

            TodoApplication.config.mainQuery = query
            if (!TodoApplication.config.hasKeepSelection) {
                TodoApplication.todoList.clearSelection()
            }
            uiHandler.forEvent(Event.QUICK_FILTER_ITEM_CLICK)
        }
    }
}

enum class Event {
    TASK_LIST_CHANGED, FILTER_CHANGED, QUICK_FILTER_ITEM_CLICK, SAVED_FILTER_ITEM_CLICK, SAVED_FILTER_ADDED, SAVED_FILTER_UPDATED, SAVED_FILTER_DELETED, SAVED_FILTERS_IMPORTED, SAVED_FILTER_RENAMED, RESUME, FONT_SIZE_CHANGED, UPDATE_PENDING_CHANGES, CLEAR_FILTER, CLEAR_SELECTION
}

enum class Mode {
    SAVED_FILTER_DRAWER, QUICK_FILTER_DRAWER, SELECTION, MAIN
}

