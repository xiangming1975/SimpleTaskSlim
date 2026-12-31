package nl.mpcjanssen.simpletask

import androidx.lifecycle.ViewModel
import nl.mpcjanssen.simpletask.task.Priority

/**
 * Shared ViewModel for the filter editor. Fragments write their current selections
 * here, so FilterActivity can build the final Query even when a fragment page has
 * been detached/recreated by ViewPager2.
 */
class FilterViewModel : ViewModel() {
    lateinit var query: Query
    val contexts = ArrayList<String>()
    val projects = ArrayList<String>()
    val priorities = ArrayList<String>()
    val sorts = ArrayList<String>()
    val tabTypes = ArrayList<String>()
    private var initialized = false

    fun isInitialized(): Boolean = initialized

    fun initialize(
        query: Query,
        contexts: List<String>,
        projects: List<String>,
        priorities: List<String>,
        sorts: List<String>,
        tabTypes: List<String>
    ) {
        if (initialized) return
        this.query = query
        this.contexts.clear()
        this.contexts.addAll(contexts)
        this.projects.clear()
        this.projects.addAll(projects)
        this.priorities.clear()
        this.priorities.addAll(priorities)
        this.sorts.clear()
        this.sorts.addAll(sorts)
        this.tabTypes.clear()
        this.tabTypes.addAll(tabTypes)
        initialized = true
    }

    fun replaceQuery(newQuery: Query) {
        query = newQuery
        sorts.clear()
        sorts.addAll(newQuery.getSort(TodoApplication.config.defaultSorts))
        initialized = true
    }

    fun updateContexts(selected: List<String>, not: Boolean) {
        if (!initialized) return
        query.contexts = ArrayList(selected)
        query.contextsNot = not
    }

    fun updateProjects(selected: List<String>, not: Boolean) {
        if (!initialized) return
        query.projects = ArrayList(selected)
        query.projectsNot = not
    }

    fun updatePriorities(selected: List<String>, not: Boolean) {
        if (!initialized) return
        query.priorities = Priority.toPriority(selected)
        query.prioritiesNot = not
    }

    fun updateOther(
        hideCompleted: Boolean,
        hideFuture: Boolean,
        hideLists: Boolean,
        hideTags: Boolean,
        hideCreateDate: Boolean,
        hideHidden: Boolean,
        createIsThreshold: Boolean
    ) {
        if (!initialized) return
        query.hideCompleted = hideCompleted
        query.hideFuture = hideFuture
        query.hideLists = hideLists
        query.hideTags = hideTags
        query.hideCreateDate = hideCreateDate
        query.hideHidden = hideHidden
        query.createIsThreshold = createIsThreshold
    }

    fun updateSorts(selected: List<String>) {
        if (!initialized) return
        query.setSort(ArrayList(selected))
    }

    fun updateScript(useScript: Boolean, script: String?, testTask: String?) {
        if (!initialized) return
        query.useScript = useScript
        query.script = script
        query.scriptTestTask = testTask
    }
}
