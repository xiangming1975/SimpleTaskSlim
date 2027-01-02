package nl.mpcjanssen.simpletask

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import nl.mpcjanssen.simpletask.remote.FileDialog
import nl.mpcjanssen.simpletask.remote.FileStore
import nl.mpcjanssen.simpletask.task.Priority
import nl.mpcjanssen.simpletask.util.*
import java.io.File
import java.io.IOException
import java.util.*

class FilterActivity : ThemedNoActionBarActivity() {
    internal var asWidgetConfigure = false
    internal var asWidgetReConfigure = false

    internal lateinit var mFilter: Query
    internal lateinit var m_app: TodoApplication

    val prefs = TodoApplication.config.prefs

    private var pager: ViewPager2? = null
    private var m_menu: Menu? = null
    private var pagerAdapter: FilterPagerAdapter? = null
    private var tabLayoutMediator: TabLayoutMediator? = null
    private var pageChangeCallback: ViewPager2.OnPageChangeCallback? = null
    private lateinit var filterViewModel: FilterViewModel
    private var m_page = 0

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.i(TAG, "Called with intent: $intent")
        m_app = application as TodoApplication

        setContentView(R.layout.filter)
        val toolbar = findViewById<Toolbar>(R.id.toolbar_edit_filter)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeAsUpIndicator(R.drawable.ic_close_white_24dp)

        val intent = intent
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE) {
            asWidgetConfigure = true
        }

        val context = applicationContext
        if (intent.getBooleanExtra(EXTRA_LOADED_SAVED_FILTER, false)) {
            if (intent.getBooleanExtra(Constants.EXTRA_WIDGET_RECONFIGURE, false)) {
                asWidgetReConfigure = true
                asWidgetConfigure = false
                setTitle(R.string.config_widget)
            } else if (asWidgetConfigure) {
                setTitle(R.string.create_widget)
            }
            mFilter = Query(intent)
        } else if (!asWidgetConfigure) {
            mFilter = Query(intent)
        } else if (intent.getBooleanExtra(Constants.EXTRA_WIDGET_RECONFIGURE, false)) {
            asWidgetReConfigure = true
            asWidgetConfigure = false
            setTitle(R.string.config_widget)
            val prefsName = intent.getIntExtra(Constants.EXTRA_WIDGET_ID, -1).toString()
            val preferences = context.getSharedPreferences(prefsName, MODE_PRIVATE)
            mFilter = Query(preferences)
        } else {
            setTitle(R.string.create_widget)
            mFilter = Query(prefs)
        }

        filterViewModel = ViewModelProvider(this)[FilterViewModel::class.java]
        if (!filterViewModel.isInitialized()) {
            val initialContexts = alfaSort(
                TodoApplication.todoList.contexts, TodoApplication.config.sortCaseSensitive, "-"
            )
            val initialProjects = alfaSort(
                TodoApplication.todoList.projects, TodoApplication.config.sortCaseSensitive, "-"
            )
            val initialPriorities = Priority.inCode(TodoApplication.todoList.priorities)
            val initialSorts = mFilter.getSort(TodoApplication.config.defaultSorts)
            val tabs = ArrayList<String>().apply {
                add(CONTEXT_TAB)
                add(PROJECT_TAB)
                add(PRIO_TAB)
                add(OTHER_TAB)
                add(SORT_TAB)
            }
            filterViewModel.initialize(
                mFilter, initialContexts, initialProjects, initialPriorities, initialSorts, tabs
            )
        } else {
            mFilter = filterViewModel.query
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!asWidgetConfigure && !asWidgetReConfigure) {
                    applyFilter()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        pagerAdapter = FilterPagerAdapter()
        pager = findViewById<ViewPager2>(R.id.pager)
        pager!!.adapter = pagerAdapter
        pager!!.offscreenPageLimit = 1

        val tabLayout = findViewById<TabLayout>(R.id.sliding_tabs)
        tabLayout.tabMode = TabLayout.MODE_SCROLLABLE
        tabLayoutMediator = TabLayoutMediator(tabLayout, pager!!) { tab, position ->
            tab.text = tabTitle(filterViewModel.tabTypes[position])
        }.also { it.attach() }

        val callback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                Log.i(TAG, "Page $position selected")
                m_page = position
            }
        }
        pageChangeCallback = callback
        pager!!.registerOnPageChangeCallback(callback)

        val activePage = prefs.getInt(getString(R.string.last_open_filter_tab), 0)
        if (activePage < (pagerAdapter?.itemCount ?: 0)) {
            pager?.setCurrentItem(activePage, false)
        }
    }

    private fun tabTitle(type: String): CharSequence {
        return when (type) {
            PROJECT_TAB -> TodoApplication.config.tagTerm
            CONTEXT_TAB -> TodoApplication.config.listTerm
            PRIO_TAB -> getString(R.string.filter_tab_header_prio)
            OTHER_TAB -> getString(R.string.filter_tab_header_other)
            SORT_TAB -> getString(R.string.filter_tab_header_sort)
            else -> type
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // Inflate the menu; this adds items to the action bar if it is present.
        val inflater = menuInflater
        inflater.inflate(R.menu.filter, menu)
        m_menu = menu
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                finish()
                return true
            }

            R.id.menu_filter_action -> {
                when {
                    asWidgetConfigure -> askWidgetName()
                    asWidgetReConfigure -> {
                        updateWidget()
                        finish()
                    }

                    else -> applyFilter()
                }
            }

            R.id.menu_filter_saved -> showSavedFiltersDialog()
            R.id.menu_filter_save -> saveCurrentFilter()
        }
        return true
    }

    private fun showSavedFiltersDialog() {
        val names = QueryStore.ids().sorted()
        if (names.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(R.string.show_filter_drawer)
                .setMessage(R.string.nav_drawer_hint)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.show_filter_drawer)
            .setItems(names.toTypedArray()) { _, which ->
                val savedQuery = QueryStore.get(names[which]).query
                loadFilterIntoEditor(savedQuery)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun loadFilterIntoEditor(query: Query) {
        val newIntent = Intent(this, FilterActivity::class.java)
        if (intent.action != null) {
            newIntent.action = intent.action
        }
        newIntent.putExtras(intent)
        newIntent.putExtra(EXTRA_LOADED_SAVED_FILTER, true)
        query.saveInIntentTrusted(newIntent)
        setIntent(newIntent)
        filterViewModel.replaceQuery(query)
        mFilter = query
        rebuildPager()
    }

    private fun rebuildPager() {
        tabLayoutMediator?.detach()
        pagerAdapter = FilterPagerAdapter()
        pager?.adapter = pagerAdapter
        pager?.offscreenPageLimit = 1
        val tabLayout = findViewById<TabLayout>(R.id.sliding_tabs)
        tabLayoutMediator = TabLayoutMediator(tabLayout, pager!!) { tab, position ->
            tab.text = tabTitle(filterViewModel.tabTypes[position])
        }.also { it.attach() }
        pager?.setCurrentItem(0, false)
        m_page = 0
    }

    private fun saveCurrentFilter() {
        val alert = AlertDialog.Builder(this)
        alert.setTitle(R.string.save_filter)
        alert.setMessage(R.string.save_filter_message)
        val input = EditText(this)
        alert.setView(input)
        input.setText(mFilter.proposedName)
        alert.setPositiveButton("Ok") { _, _ ->
            val value = input.text?.toString()?.trim()
            if (value.isNullOrEmpty()) {
                showToastShort(applicationContext, R.string.filter_name_empty)
            } else {
                QueryStore.save(mFilter, value)
                showToastShort(applicationContext, R.string.filter_saved)
            }
        }
        alert.setNegativeButton("Cancel") { _, _ -> }
        alert.show()
    }

    private fun createFilterIntent(): Intent {
        val target = Intent(this, Simpletask::class.java)
        target.action = Constants.INTENT_START_FILTER

        mFilter.saveInIntentTrusted(target)
        target.putExtra("name", mFilter.proposedName)

        return target
    }

    private fun updateWidget() {
        val widgetId = intent.getIntExtra(Constants.EXTRA_WIDGET_ID, 0)
        Log.i(TAG, "Saving settings for widget $widgetId")
        val preferences = applicationContext.getSharedPreferences("" + widgetId, MODE_PRIVATE)
        mFilter.saveInPrefs(preferences)

        broadcastRefreshWidgets()
    }

    private fun createWidget(name: String) {
        val intent = intent
        val extras = intent.extras

        if (extras != null) {
            val mAppWidgetId: Int
            mAppWidgetId = extras.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
            )

            val context = applicationContext

            // Store widget applyFilter
            val preferences = context.getSharedPreferences("" + mAppWidgetId, MODE_PRIVATE)
            val namedFilter = NamedQuery(name, mFilter)
            namedFilter.saveInPrefs(preferences)

            val appWidgetManager = AppWidgetManager.getInstance(context)
            MyAppWidgetProvider.updateAppWidget(
                context, appWidgetManager, mAppWidgetId, name
            )

            val resultValue = Intent(applicationContext, AppWidgetService::class.java)
            resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mAppWidgetId)
            setResult(RESULT_OK, resultValue)
            finish()
        }
    }

    private fun applyFilter() {
        val data = createFilterIntent()
        startActivity(data)
        finish()
    }

    private fun askWidgetName() {
        val alert = AlertDialog.Builder(this)

        alert.setTitle("Create widget")
        alert.setMessage("Widget title")
        val name: String = mFilter.proposedName

        // Set an EditText view to get user input
        val input = EditText(this)
        alert.setView(input)
        input.setText(name)

        alert.setPositiveButton("Ok") { _, _ ->
            val value = input.text.toString()
            if (value == "") {
                showToastShort(applicationContext, R.string.widget_name_empty)
            } else {
                createWidget(value)
            }
        }
        alert.setNegativeButton("Cancel") { _, _ -> }

        alert.show()
    }

    override fun onDestroy() {
        prefs.edit().putInt(getString(R.string.last_open_filter_tab), m_page).apply()
        pageChangeCallback?.let { pager?.unregisterOnPageChangeCallback(it) }
        pageChangeCallback = null
        tabLayoutMediator?.detach()
        tabLayoutMediator = null
        super.onDestroy()
    }

    private inner class FilterPagerAdapter : FragmentStateAdapter(this) {
        override fun getItemCount(): Int = filterViewModel.tabTypes.size

        override fun getItemId(position: Int): Long {
            return filterViewModel.tabTypes[position].hashCode().toLong()
        }

        override fun createFragment(position: Int): Fragment {
            val vm = filterViewModel
            val query = vm.query
            val type = vm.tabTypes[position]
            return when (type) {
                CONTEXT_TAB -> FilterListFragment().apply {
                    arguments = Bundle().apply {
                        putStringArrayList(FILTER_ITEMS, vm.contexts)
                        putStringArrayList(INITIAL_SELECTED_ITEMS, query.contexts)
                        putBoolean(INITIAL_NOT, query.contextsNot)
                        putString(TAB_TYPE, CONTEXT_TAB)
                    }
                }
                PROJECT_TAB -> FilterListFragment().apply {
                    arguments = Bundle().apply {
                        putStringArrayList(FILTER_ITEMS, vm.projects)
                        putStringArrayList(INITIAL_SELECTED_ITEMS, query.projects)
                        putBoolean(INITIAL_NOT, query.projectsNot)
                        putString(TAB_TYPE, PROJECT_TAB)
                    }
                }
                PRIO_TAB -> FilterListFragment().apply {
                    arguments = Bundle().apply {
                        putStringArrayList(FILTER_ITEMS, vm.priorities)
                        putStringArrayList(INITIAL_SELECTED_ITEMS, Priority.inCode(query.priorities))
                        putBoolean(INITIAL_NOT, query.prioritiesNot)
                        putString(TAB_TYPE, PRIO_TAB)
                    }
                }
                OTHER_TAB -> FilterOtherFragment().apply {
                    arguments = Bundle().apply {
                        putBoolean(Query.INTENT_HIDE_COMPLETED_FILTER, query.hideCompleted)
                        putBoolean(Query.INTENT_HIDE_FUTURE_FILTER, query.hideFuture)
                        putBoolean(Query.INTENT_HIDE_HIDDEN_FILTER, query.hideHidden)
                        putBoolean(Query.INTENT_CREATE_AS_THRESHOLD, query.createIsThreshold)
                        putString(TAB_TYPE, OTHER_TAB)
                    }
                }
                SORT_TAB -> FilterSortFragment().apply {
                    arguments = Bundle().apply {
                        putStringArrayList(FILTER_ITEMS, vm.sorts)
                        putString(TAB_TYPE, SORT_TAB)
                    }
                }
                else -> Fragment()
            }
        }
    }

    companion object {
        const val TAG = "FilterActivity"
        const val TAB_TYPE = "type"
        const val CONTEXT_TAB = "context"
        const val PROJECT_TAB = "project"
        const val PRIO_TAB = "prio"
        const val OTHER_TAB = "other"
        const val SORT_TAB = "sort"

        // Constants for saving state
        const val FILTER_ITEMS = "items"
        const val INITIAL_SELECTED_ITEMS = "initialSelectedItems"
        const val INITIAL_NOT = "initialNot"
        const val EXTRA_LOADED_SAVED_FILTER = "loaded_saved_filter"
    }
}