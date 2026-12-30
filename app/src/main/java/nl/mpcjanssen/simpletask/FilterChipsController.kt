package nl.mpcjanssen.simpletask

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import nl.mpcjanssen.simpletask.databinding.MainBinding
import nl.mpcjanssen.simpletask.task.Priority

/**
 * Renders the filter chip bar between the toolbar and the task list.
 *
 * Chips are rebuilt only when the filter fingerprint changes; the count chip is
 * then updated in place so list refreshes do not recreate the whole bar.
 *
 * Visual classes (report §2.1): neutral count chip, primary include chips,
 * red exclude chips, dimmed display-option chips. Long-pressing an exclude
 * chip flips it back to include.
 */
class FilterChipsController(
    private val activity: Simpletask,
    private val binding: MainBinding,
    private val onChange: () -> Unit
) {
    private var lastFingerprint: String? = null
    private var lastCountText: String? = null

    /** Rebuilds chips when the filter changed; refreshes the count chip in place otherwise. */
    fun update() {
        val query = TodoApplication.config.mainQuery
        val visible = query.hasFilter()
        binding.actionbar.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) {
            binding.filterChips.removeAllViews()
            lastFingerprint = null
            lastCountText = null
            return
        }

        val fingerprint = query.filterFingerprint()
        val countText = "${activity.taskAdapter.countVisibleTasks}/${activity.taskAdapter.countTotalTasks}"
        if (fingerprint == lastFingerprint) {
            updateCountChipInPlace(countText)
            return
        }
        lastFingerprint = fingerprint
        binding.filterChips.removeAllViews()

        addCountChip(countText)
        val changeQuery: ((Query) -> Unit) -> Unit = { mutator ->
            val q = TodoApplication.config.mainQuery
            mutator(q)
            TodoApplication.config.mainQuery = q
            onChange()
        }

        query.contexts.toList().forEach { context ->
            val excluded = query.contextsNot
            addChip(
                label = if (excluded) "!@$context" else "@$context",
                style = if (excluded) ChipStyle.EXCLUDE else ChipStyle.INCLUDE,
                onInvert = { changeQuery { q -> q.contextsNot = !q.contextsNot } }
            ) {
                changeQuery { q ->
                    q.contexts.remove(context)
                    if (q.contexts.isEmpty()) q.contextsNot = false
                }
            }
        }
        query.contextsExclude.toList().forEach { context ->
            addChip(
                label = "!@$context",
                style = ChipStyle.EXCLUDE,
                onRemove = { changeQuery { q -> q.contextsExclude.remove(context) } }
            )
        }
        query.projects.toList().forEach { project ->
            val excluded = query.projectsNot
            addChip(
                label = if (excluded) "!+$project" else "+$project",
                style = if (excluded) ChipStyle.EXCLUDE else ChipStyle.INCLUDE,
                onInvert = { changeQuery { q -> q.projectsNot = !q.projectsNot } }
            ) {
                changeQuery { q ->
                    q.projects.remove(project)
                    if (q.projects.isEmpty()) q.projectsNot = false
                }
            }
        }
        query.projectsExclude.toList().forEach { project ->
            addChip(
                label = "!+$project",
                style = ChipStyle.EXCLUDE,
                onRemove = { changeQuery { q -> q.projectsExclude.remove(project) } }
            )
        }
        query.priorities.toList().forEach { priority ->
            val label = if (priority == Priority.NONE) "-" else "P${priority.code}"
            addChip(label, ChipStyle.INCLUDE) {
                changeQuery { q -> q.priorities.remove(priority) }
            }
        }
        query.search?.takeIf { it.isNotEmpty() }?.let { search ->
            addChip("${activity.getString(R.string.search)}: $search", ChipStyle.INCLUDE) {
                changeQuery { q -> q.search = null }
            }
        }
        if (query.useScript || !query.script.isNullOrEmpty()) {
            addChip(activity.getString(R.string.script), ChipStyle.INCLUDE) {
                changeQuery { q ->
                    q.useScript = false
                    q.script = null
                    q.scriptTestTask = null
                }
            }
        }
        if (query.hideCompleted) {
            addChip(activity.getString(R.string.filter_chip_hide_completed), ChipStyle.OPTION) {
                changeQuery { q -> q.hideCompleted = false }
            }
        }
        if (query.hideFuture) {
            addChip(activity.getString(R.string.filter_chip_hide_future), ChipStyle.OPTION) {
                changeQuery { q -> q.hideFuture = false }
            }
        }
        if (!query.hideHidden) {
            addChip(activity.getString(R.string.filter_chip_show_hidden), ChipStyle.OPTION) {
                changeQuery { q -> q.hideHidden = true }
            }
        }
        if (query.hideLists) {
            addChip(activity.getString(R.string.filter_chip_hide_lists), ChipStyle.OPTION) {
                changeQuery { q -> q.hideLists = false }
            }
        }
        if (query.hideTags) {
            addChip(activity.getString(R.string.filter_chip_hide_tags), ChipStyle.OPTION) {
                changeQuery { q -> q.hideTags = false }
            }
        }
        if (query.hideCreateDate) {
            addChip(activity.getString(R.string.filter_chip_hide_create_date), ChipStyle.OPTION) {
                changeQuery { q -> q.hideCreateDate = false }
            }
        }
        if (query.createIsThreshold) {
            addChip(activity.getString(R.string.filter_chip_create_is_threshold), ChipStyle.OPTION) {
                changeQuery { q -> q.createIsThreshold = false }
            }
        }
    }

    private fun updateCountChipInPlace(countText: String) {
        if (countText == lastCountText) return
        lastCountText = countText
        val chip = binding.filterChips.getChildAt(0) as? TextView ?: return
        chip.text = countText
        chip.contentDescription = countText
    }

    private fun addCountChip(countText: String) {
        val chip = TextView(activity)
        chip.text = countText
        chip.textSize = 13f
        chip.setTextColor(ContextCompat.getColor(activity, R.color.white))
        chip.setBackgroundResource(R.drawable.bg_filter_chip)
        chip.setPadding(dp(10), dp(4), dp(10), dp(4))
        chip.isSingleLine = true
        chip.contentDescription = countText
        chip.layoutParams = chipParams()
        binding.filterChips.addView(chip)
        lastCountText = countText
    }

    private fun addChip(
        label: String,
        style: ChipStyle,
        onInvert: (() -> Unit)? = null,
        onRemove: () -> Unit
    ) {
        val chip = TextView(activity)
        chip.text = "$label  ×"
        chip.textSize = 13f
        chip.setTextColor(ContextCompat.getColor(activity, style.textColorRes))
        chip.setBackgroundResource(style.backgroundRes)
        chip.setPadding(dp(10), dp(4), dp(10), dp(4))
        chip.isSingleLine = true
        chip.contentDescription = activity.getString(R.string.remove_filter) + ": " + label
        chip.setOnClickListener { onRemove() }
        if (onInvert != null) {
            chip.setOnLongClickListener {
                onInvert()
                true
            }
        }
        chip.layoutParams = chipParams()
        binding.filterChips.addView(chip)
    }

    private fun chipParams(): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.marginEnd = dp(6)
        return params
    }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private enum class ChipStyle(val textColorRes: Int, val backgroundRes: Int) {
        INCLUDE(R.color.white, R.drawable.bg_filter_chip),
        EXCLUDE(R.color.white, R.drawable.bg_filter_chip_exclude),
        OPTION(R.color.chip_option_text, R.drawable.bg_filter_chip_option)
    }
}
