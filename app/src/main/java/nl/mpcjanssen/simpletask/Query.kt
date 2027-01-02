package nl.mpcjanssen.simpletask

import android.app.SearchManager
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log

import nl.mpcjanssen.simpletask.task.*
import nl.mpcjanssen.simpletask.util.join
import nl.mpcjanssen.simpletask.util.todayAsString
import org.json.JSONObject
import java.util.*

data class NamedQuery(val name: String, val query: Query) {
    fun saveInPrefs(prefs: SharedPreferences) {
        query.saveInPrefs(prefs)
        prefs.edit().apply { putString(INTENT_TITLE, name) }.apply()
    }

    companion object {
        const val INTENT_TITLE = "TITLE"

        fun initFromPrefs(
            prefs: SharedPreferences, fallbackTitle: String
        ): NamedQuery {
            val query = Query(prefs)
            val name = prefs.getString(INTENT_TITLE, null) ?: JSONObject(
                prefs.getString(
                    Query.INTENT_JSON, "{}"
                )!!
            ).optString(INTENT_TITLE, fallbackTitle)

            return NamedQuery(name, query)
        }
    }
}

/**
 * Active applyFilter, has methods for serialization in several formats
 */
class Query() {
    var priorities = ArrayList<Priority>()
    var contexts = ArrayList<String>()
    var projects = ArrayList<String>()
    var contextsExclude = ArrayList<String>()
    var projectsExclude = ArrayList<String>()
    private var sorts: ArrayList<String>? = ArrayList()
    var projectsNot = false
    var search: String? = null
    var prioritiesNot = false
    var contextsNot = false
    var hideCompleted = false
    var hideFuture = false
    var hideHidden = true
    var createIsThreshold = false

    constructor(json: JSONObject) : this() {
        initFromJSON(json)
    }

    constructor(intent: Intent) : this() {
        initFromIntent(intent)
    }

    constructor(prefs: SharedPreferences) : this() {
        initFromPrefs(prefs)
    }

    override fun toString(): String {
        return join(sorts, ",")
    }

    val prefill
        get() : String {
            val prefillLists =
                if (!contextsNot && contexts.size == 1 && contexts[0] != "-") "@${contexts[0]}" else ""
            val prefillTags =
                if (!projectsNot && projects.size == 1 && projects[0] != "-") "+${projects[0]}" else ""
            return " $prefillLists $prefillTags".trimEnd()
        }

    fun saveInJSON(json: JSONObject = JSONObject()): JSONObject {
        return json.apply {
            put(INTENT_CONTEXTS_FILTER, join(contexts, "\n"))
            put(INTENT_CONTEXTS_FILTER_NOT, contextsNot)
            put(INTENT_CONTEXTS_EXCLUDE, join(contextsExclude, "\n"))
            put(INTENT_PROJECTS_FILTER, join(projects, "\n"))
            put(INTENT_PROJECTS_FILTER_NOT, projectsNot)
            put(INTENT_PROJECTS_EXCLUDE, join(projectsExclude, "\n"))
            put(INTENT_PRIORITIES_FILTER, join(Priority.inCode(priorities), "\n"))
            put(INTENT_PRIORITIES_FILTER_NOT, prioritiesNot)
            put(INTENT_SORT_ORDER, join(sorts, "\n"))
            put(INTENT_HIDE_COMPLETED_FILTER, hideCompleted)
            put(INTENT_HIDE_FUTURE_FILTER, hideFuture)
            put(INTENT_HIDE_HIDDEN_FILTER, hideHidden)
            put(INTENT_CREATE_AS_THRESHOLD, createIsThreshold)
            put(SearchManager.QUERY, search)
        }
    }

    private fun initFromJSON(json: JSONObject?): Query {
        if (json == null) {
            return this
        }

        val prios = json.optString(INTENT_PRIORITIES_FILTER)
        val tags = json.optString(INTENT_PROJECTS_FILTER)
        val lists = json.optString(INTENT_CONTEXTS_FILTER)
        val excludedLists = json.optString(INTENT_CONTEXTS_EXCLUDE)
        val excludedTags = json.optString(INTENT_PROJECTS_EXCLUDE)
        val sorts = json.optString(INTENT_SORT_ORDER)

        prioritiesNot = json.optBoolean(INTENT_PRIORITIES_FILTER_NOT)
        projectsNot = json.optBoolean(INTENT_PROJECTS_FILTER_NOT)
        contextsNot = json.optBoolean(INTENT_CONTEXTS_FILTER_NOT)

        hideCompleted = json.optBoolean(INTENT_HIDE_COMPLETED_FILTER)
        hideFuture = json.optBoolean(
            INTENT_HIDE_FUTURE_FILTER
        )
        // Older JSON filter definitions did not contain HIDEHIDDEN; the historical
        // default is true (hidden tasks are hidden).
        hideHidden = json.optBoolean(
            INTENT_HIDE_HIDDEN_FILTER, true
        )

        createIsThreshold = json.optBoolean(
            INTENT_CREATE_AS_THRESHOLD
        )

        search = json.optString(SearchManager.QUERY)

        if (sorts != null && sorts != "") {
            this@Query.sorts = ArrayList(listOf(*sorts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (prios != null && prios != "") {
            priorities = Priority.toPriority(listOf(*prios.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (tags != null && tags != "") {
            this.projects = ArrayList(listOf(*tags.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (lists != null && lists != "") {
            this.contexts = ArrayList(listOf(*lists.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (excludedLists != null && excludedLists != "") {
            this.contextsExclude = ArrayList(listOf(*excludedLists.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }
        if (excludedTags != null && excludedTags != "") {
            this.projectsExclude = ArrayList(listOf(*excludedTags.split(INTENT_EXTRA_DELIMITERS.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
            )
            )
        }

        return this
    }

    fun hasFilter(): Boolean {
        return contexts.size + projects.size + priorities.size > 0 ||
            contextsExclude.isNotEmpty() || projectsExclude.isNotEmpty() ||
            !search.isNullOrEmpty() ||
            hideCompleted || hideFuture ||
            !hideHidden || createIsThreshold ||
            contextsNot || projectsNot || prioritiesNot
    }

    fun getTitle(
        visible: Int,
        total: Int,
        prio: CharSequence,
        tag: CharSequence,
        list: CharSequence,
        search: CharSequence,
        filterApplied: CharSequence,
        noFilter: CharSequence
    ): String {
        var filterTitle = "" + filterApplied
        if (hasFilter()) {
            filterTitle = "($visible/$total) $filterTitle"
            val activeParts = ArrayList<String>()
            if (priorities.isNotEmpty()) {
                activeParts.add(prio.toString())
            }
            if (projects.isNotEmpty()) {
                activeParts.add(tag.toString())
            }
            if (contexts.isNotEmpty()) {
                activeParts.add(list.toString())
            }
            if (!this.search.isNullOrEmpty()) {
                activeParts.add(search.toString())
            }
            filterTitle = filterTitle + " " + join(activeParts, ",")
        } else {
            filterTitle = "" + noFilter
        }

        return filterTitle
    }

    val proposedName: String
        get() {
            val appliedFilters = ArrayList<String>()
            appliedFilters.addAll(contexts)
            appliedFilters.remove("-")
            appliedFilters.addAll(Priority.inCode(priorities))
            appliedFilters.addAll(projects)
            appliedFilters.remove("-")

            return if (appliedFilters.size == 1) {
                appliedFilters[0]
            } else {
                ""
            }
        }

    fun getSort(defaultSort: Array<String>?): ArrayList<String> {
        var sorts = sorts
        if (sorts == null || sorts.isEmpty() || sorts[0].isEmpty()) {
            // Set a default sort
            sorts = defaultSortList(defaultSort)
        }
        return sorts
    }

    private inline val json: JSONObject get() = this.saveInJSON()

    fun saveInIntent(target: Intent?): Intent? {
        return target?.apply {
            putExtra(INTENT_JSON, saveInJSON(JSONObject()).toString(2))
        }
    }

    fun saveInIntentTrusted(target: Intent?): Intent? {
        return saveInIntent(target)
    }

    fun saveInPrefs(prefs: SharedPreferences?) {
        prefs?.edit()?.putString(INTENT_JSON, json.toString(2))?.apply()
    }

    /**
     * Stable fingerprint of the filtering criteria, ignoring sort order so a
     * drag-reorder does not make an active saved filter look inactive.
     */
    fun filterFingerprint(): String {
        val copy = saveInJSON(JSONObject())
        copy.remove(INTENT_SORT_ORDER)
        return copy.toString(2)
    }

    fun clear(): Query {
        priorities = ArrayList<Priority>()
        contexts = ArrayList<String>()
        projects = ArrayList<String>()
        contextsExclude = ArrayList<String>()
        projectsExclude = ArrayList<String>()
        projectsNot = false
        search = null
        prioritiesNot = false
        contextsNot = false
        hideCompleted = false
        hideFuture = false
        hideHidden = true
        createIsThreshold = false
        sorts = ArrayList()

        return this
    }

    fun applyFilter(items: List<Task>?, showSelected: Boolean): List<Task> {
        val filter = AndFilter()
        if (items == null) {
            return ArrayList()
        }

        try {
            val today = todayAsString
            return items.filter {
                if (showSelected && TodoApplication.todoList.isSelected(it)) {
                    return@filter true
                }
                if (this.hideCompleted && it.isCompleted()) {
                    return@filter false
                }
                if (this.hideFuture && it.inFuture(today, createIsThreshold)) {
                    return@filter false
                }
                if (this.hideHidden && it.isHidden()) {
                    return@filter false
                }
                if ("" == it.inFileFormat(false).trim { it <= ' ' }) {
                    return@filter false
                }
                if (!filter.apply(it)) {
                    return@filter false
                }
                return@filter true
            }
        } catch (e: Exception) {
            Log.d(TAG, "Filtering failed " + e.message)
        }

        return ArrayList()
    }

    fun setSort(sort: ArrayList<String>) {
        this.sorts = sort
    }

    private inner class AndFilter {
        private val filters = ArrayList<TaskFilter>()

        init {
            filters.clear()
            if (priorities.isNotEmpty()) {
                addFilter(ByPriorityFilter(priorities, prioritiesNot))
            }
            if (contexts.isNotEmpty()) {
                addFilter(ByContextFilter(contexts, contextsNot))
            }
            if (projects.isNotEmpty()) {
                addFilter(ByProjectFilter(projects, projectsNot))
            }
            if (contextsExclude.isNotEmpty()) {
                addFilter(ByContextFilter(contextsExclude, true))
            }
            if (projectsExclude.isNotEmpty()) {
                addFilter(ByProjectFilter(projectsExclude, true))
            }
            if (!search.isNullOrEmpty()) {
                addFilter(ByTextFilter(search, false))
            }
        }

        fun addFilter(filter: TaskFilter?) {
            if (filter != null) {
                filters.add(filter)
            }
        }

        fun apply(input: Task): Boolean {
            return filters.all { it.apply(input) }
        }
    }

    companion object {
        internal val TAG = Query::class.java.simpleName

        const val NORMAL_SORT = "+"
        const val REVERSED_SORT = "-"
        const val SORT_SEPARATOR = "!"

        /** Sort key that represents the manual, file-based order (used by MultiComparator). */
        const val SORT_KEY_FILE_ORDER = "file_order"

        /** Sort key list built from the configured default sort keys. */
        fun defaultSortList(defaultSort: Array<String>?): ArrayList<String> {
            val sorts = ArrayList<String>()
            if (defaultSort == null) {
                return sorts
            }
            for (type in defaultSort) {
                sorts.add(NORMAL_SORT + SORT_SEPARATOR + type)
            }
            return sorts
        }

        // Strings used in intent extras and other_preferences
        //
        // Do NOT modify this without good reason.
        // Changing this will break existing shortcuts and widgets

        const val INTENT_JSON = "JSON"
        const val INTENT_SORT_ORDER = "SORTS"
        const val INTENT_CONTEXTS_FILTER = "CONTEXTS"
        const val INTENT_PROJECTS_FILTER = "PROJECTS"
        const val INTENT_PRIORITIES_FILTER = "PRIORITIES"
        const val INTENT_CONTEXTS_FILTER_NOT = "CONTEXTSnot"
        const val INTENT_PROJECTS_FILTER_NOT = "PROJECTSnot"
        const val INTENT_PRIORITIES_FILTER_NOT = "PRIORITIESnot"
        const val INTENT_CONTEXTS_EXCLUDE = "CONTEXTS_EXCLUDE"
        const val INTENT_PROJECTS_EXCLUDE = "PROJECTS_EXCLUDE"

        const val INTENT_HIDE_COMPLETED_FILTER = "HIDECOMPLETED"
        const val INTENT_HIDE_FUTURE_FILTER = "HIDEFUTURE"
        const val INTENT_HIDE_HIDDEN_FILTER = "HIDEHIDDEN"

        const val INTENT_CREATE_AS_THRESHOLD = "CREATEISTHRESHOLD"

        const val INTENT_EXTRA_DELIMITERS = "\n"
    }

    private fun initFromIntent(intent: Intent): Query {
        if (intent.hasExtra(INTENT_JSON)) {
            val jsonFromIntent = intent.getStringExtra(INTENT_JSON)!!
            // Malformed JSON from an external caller must not crash the main activity.
            try {
                initFromJSON(JSONObject(jsonFromIntent))
            } catch (e: Exception) {
                Log.w(TAG, "Ignoring malformed filter JSON from intent", e)
                return this
            }
        } else {
            val projects: String?
            val contexts: String?

            // Older non JSON version of applyFilter. Use legacy loading
            val prios = intent.getStringExtra(INTENT_PRIORITIES_FILTER)
            projects = intent.getStringExtra(INTENT_PROJECTS_FILTER)
            contexts = intent.getStringExtra(INTENT_CONTEXTS_FILTER)
            val sorts = intent.getStringExtra(INTENT_SORT_ORDER)

            prioritiesNot = intent.getBooleanExtra(
                INTENT_PRIORITIES_FILTER_NOT, false
            )
            projectsNot = intent.getBooleanExtra(
                INTENT_PROJECTS_FILTER_NOT, false
            )
            contextsNot = intent.getBooleanExtra(
                INTENT_CONTEXTS_FILTER_NOT, false
            )
            hideCompleted = intent.getBooleanExtra(
                INTENT_HIDE_COMPLETED_FILTER, false
            )
            hideFuture = intent.getBooleanExtra(
                INTENT_HIDE_FUTURE_FILTER, false
            )
            hideHidden = intent.getBooleanExtra(
                INTENT_HIDE_HIDDEN_FILTER, true
            )
            search = intent.getStringExtra(SearchManager.QUERY)
            if (sorts != null && sorts != "") {
                this@Query.sorts = ArrayList(
                    listOf(
                        *sorts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (prios != null && prios != "") {
                priorities = Priority.toPriority(
                    listOf(
                        *prios.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (projects != null && projects != "") {
                this.projects = ArrayList(
                    listOf(
                        *projects.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
            if (contexts != null && contexts != "") {
                this.contexts = ArrayList(
                    listOf(
                        *contexts.split(INTENT_EXTRA_DELIMITERS.toRegex())
                            .dropLastWhile { it.isEmpty() }.toTypedArray()
                    )
                )
            }
        }

        return this
    }

    private fun initFromPrefs(prefs: SharedPreferences): Query {
        val jsonFromPref = prefs.getString(INTENT_JSON, null)
        if (jsonFromPref != null) {
            initFromJSON(JSONObject(jsonFromPref))
        } else {
            // Older non JSON version of applyFilter. Use legacy loading
            sorts = ArrayList<String>()
            sorts!!.addAll(listOf(*prefs.getString(INTENT_SORT_ORDER, "")!!
                .split(INTENT_EXTRA_DELIMITERS.toRegex()).dropLastWhile { it.isEmpty() }
                .toTypedArray()))
            contexts = ArrayList(
                prefs.getStringSet(
                    INTENT_CONTEXTS_FILTER, null
                ) ?: emptySet<String>()
            )
            priorities = Priority.toPriority(
                ArrayList(
                    prefs.getStringSet(INTENT_PRIORITIES_FILTER, null) ?: emptySet<String>()
                )
            )
            projects = ArrayList(
                prefs.getStringSet(
                    INTENT_PROJECTS_FILTER, null
                ) ?: emptySet<String>()
            )
            contextsNot = prefs.getBoolean(INTENT_CONTEXTS_FILTER_NOT, false)
            prioritiesNot = prefs.getBoolean(INTENT_PRIORITIES_FILTER_NOT, false)
            projectsNot = prefs.getBoolean(INTENT_PROJECTS_FILTER_NOT, false)
            hideCompleted = prefs.getBoolean(INTENT_HIDE_COMPLETED_FILTER, false)
            hideFuture = prefs.getBoolean(INTENT_HIDE_FUTURE_FILTER, false)
            hideHidden = prefs.getBoolean(INTENT_HIDE_HIDDEN_FILTER, true)
            search = prefs.getString(SearchManager.QUERY, null)
        }

        return this
    }
}
