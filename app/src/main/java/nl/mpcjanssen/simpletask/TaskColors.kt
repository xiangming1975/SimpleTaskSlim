package nl.mpcjanssen.simpletask

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import nl.mpcjanssen.simpletask.util.alfaSort
import nl.mpcjanssen.simpletask.util.showToastShort
import java.util.Locale

/**
 * Default per-item colors. Priorities use five semantic levels mapped onto the
 * todo.txt codes (A)-(E); lists and projects ship with a few common preset
 * names. Custom colors chosen by the user (stored in Config) override these.
 */
object TaskColorDefaults {
    data class PrioLevel(val code: String, val labelRes: Int, val color: Int)

    val PRIORITY_LEVELS = listOf(
        PrioLevel("A", R.string.prio_level_urgent, 0xFFCC0000.toInt()),
        PrioLevel("B", R.string.prio_level_important, 0xFFFF8800.toInt()),
        PrioLevel("C", R.string.prio_level_normal, 0xFF669900.toInt()),
        PrioLevel("D", R.string.prio_level_low, 0xFF0099CC.toInt()),
        PrioLevel("E", R.string.prio_level_no_rush, 0xFFAAAAAA.toInt())
    )

    val PRESET_LISTS = linkedMapOf(
        "工作" to 0xFF1976D2.toInt(), // blue
        "生活" to 0xFF388E3C.toInt(), // green
        "会议" to 0xFFF57C00.toInt(), // orange
        "学习" to 0xFF512DA8.toInt(), // deep purple
        "购物" to 0xFFC2185B.toInt(), // pink
        "健康" to 0xFF00796B.toInt()  // teal
    )

    val PRESET_PROJECTS = linkedMapOf(
        "工作" to 0xFF1976D2.toInt(), // blue
        "个人" to 0xFF388E3C.toInt(), // green
        "家庭" to 0xFF00796B.toInt(), // teal
        "理财" to 0xFFF57C00.toInt(), // orange
        "开发" to 0xFF512DA8.toInt(), // deep purple
        "旅行" to 0xFFC2185B.toInt()  // pink
    )

    fun defaultColor(key: String): Int? = when {
        key.startsWith("prio:") ->
            PRIORITY_LEVELS.firstOrNull { it.code == key.removePrefix("prio:") }?.color
        key.startsWith("list:") -> PRESET_LISTS[key.removePrefix("list:")]
        key.startsWith("project:") -> PRESET_PROJECTS[key.removePrefix("project:")]
        else -> null
    }
}

/**
 * Editor for per-item task colors. Colors are stored as a flat JSON map in the
 * default SharedPreferences (see Config) and applied when tasks render, both in
 * the main list and in the home screen widgets.
 *
 * Keys are "list:<name>", "project:<name>" and "prio:<code>". Items without a
 * stored color fall back to [TaskColorDefaults].
 */
class TaskColorsActivity : ThemedNoActionBarActivity() {

    private class TabDef(
        val title: String,
        val items: () -> List<Pair<String, String>>
    )

    private lateinit var tabDefs: List<TabDef>
    private val tabButtons = ArrayList<Button>()
    private var currentTab = 0
    private var grid: GridView? = null
    private var emptyView: TextView? = null
    private val chipId = View.generateViewId()
    private val labelId = View.generateViewId()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, 0)
        }
        tabDefs = listOf(
            TabDef(getString(R.string.filter_tab_header_prio)) { priorityItems() },
            TabDef(TodoApplication.config.listTerm) { listItems() },
            TabDef(TodoApplication.config.tagTerm) { projectItems() }
        )
        currentTab = currentTab.coerceIn(0, tabDefs.size - 1)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        val toolbar = Toolbar(this)
        root.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setTitle(R.string.task_colors_title)

        val tabsRow = LinearLayout(this)
        tabsRow.orientation = LinearLayout.HORIZONTAL
        tabDefs.forEachIndexed { index, def ->
            val button = Button(this)
            button.text = def.title
            button.isAllCaps = false
            button.textSize = 14f
            button.setOnClickListener { selectTab(index) }
            tabButtons.add(button)
            tabsRow.addView(
                button,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        root.addView(
            tabsRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        grid = GridView(this)
        grid?.numColumns = 3
        grid?.horizontalSpacing = px(6)
        grid?.verticalSpacing = px(6)
        grid?.setPadding(px(8), px(8), px(8), px(8))
        root.addView(
            grid,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )

        emptyView = TextView(this)
        emptyView?.gravity = Gravity.CENTER
        emptyView?.setPadding(px(24), px(24), px(24), px(24))
        emptyView?.setText(R.string.task_colors_empty)
        emptyView?.visibility = View.GONE
        root.addView(
            emptyView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        grid?.emptyView = emptyView

        setContentView(root)
        selectTab(currentTab)
    }

    /** Five semantic priority levels, always available. */
    private fun priorityItems(): List<Pair<String, String>> {
        return TaskColorDefaults.PRIORITY_LEVELS.map { level ->
            "prio:${level.code}" to "${getString(level.labelRes)} (${level.code})"
        }
    }

    /** Preset list names first, then any other lists found in the todo file. */
    private fun listItems(): List<Pair<String, String>> {
        val presets = TaskColorDefaults.PRESET_LISTS.keys
        val extras = alfaSort(TodoApplication.todoList.contexts.filter { it !in presets })
        return (presets + extras).map { "list:$it" to "@$it" }
    }

    /** Preset project names first, then any other projects found in the todo file. */
    private fun projectItems(): List<Pair<String, String>> {
        val presets = TaskColorDefaults.PRESET_PROJECTS.keys
        val extras = alfaSort(TodoApplication.todoList.projects.filter { it !in presets })
        return (presets + extras).map { "project:$it" to "+$it" }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, currentTab)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        // No menu items; the action bar only hosts the close button.
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun selectTab(index: Int) {
        currentTab = index
        tabButtons.forEachIndexed { i, button ->
            button.setBackgroundColor(
                if (i == currentTab) 0x33888888 else Color.TRANSPARENT
            )
        }
        grid?.adapter = ColorAdapter(tabDefs[currentTab].items())
    }

    private fun effectiveColor(key: String): Int {
        return TodoApplication.config.colorFor(key)
            ?: TaskColorDefaults.defaultColor(key)
            ?: 0xFFCCCCCC.toInt()
    }

    private fun promptColor(key: String, label: String) {
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(px(16), px(8), px(16), 0)

        val presetGrid = GridView(this)
        presetGrid.numColumns = 6
        presetGrid.horizontalSpacing = px(6)
        presetGrid.verticalSpacing = px(6)
        presetGrid.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, px(180)
        )
        presetGrid.adapter = PresetAdapter()

        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setSingleLine()
        input.hint = "#RRGGBB"
        input.setText(colorString(effectiveColor(key)))

        content.addView(presetGrid)
        content.addView(input)

        val dialog = AlertDialog.Builder(this)
            .setTitle(label)
            .setView(content)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.task_colors_reset, null)
            .setNegativeButton(R.string.cancel, null)
            .show()

        presetGrid.setOnItemClickListener { _, _, position, _ ->
            input.setText(colorString(PRESET_COLORS[position]))
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val parsed = parseColorOrNull(input.text.toString().trim())
            if (parsed == null) {
                showToastShort(applicationContext, R.string.task_colors_invalid)
            } else {
                TodoApplication.config.setTaskColor(key, parsed)
                refreshAfterChange()
                dialog.dismiss()
            }
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            TodoApplication.config.removeTaskColor(key)
            refreshAfterChange()
            dialog.dismiss()
        }
    }

    private fun refreshAfterChange() {
        grid?.adapter = ColorAdapter(tabDefs[currentTab].items())
    }

    private fun px(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun parseColorOrNull(text: String): Int? {
        val body = text.removePrefix("#")
        if (body.length != 6 && body.length != 8) {
            return null
        }
        return try {
            Color.parseColor("#$body")
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun colorString(color: Int): String {
        return String.format(Locale.US, "#%06X", 0xFFFFFF and color)
    }

    private inner class ColorAdapter(
        private val items: List<Pair<String, String>>
    ) : BaseAdapter() {
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): Pair<String, String> = items[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = convertView as? LinearLayout ?: createSwatch()
            val (key, label) = items[position]
            val labelText = cell.findViewById<TextView>(labelId)
            val chip = cell.findViewById<View>(chipId)
            labelText.text = label
            chip.background = ColorDrawable(effectiveColor(key))
            cell.setOnClickListener { promptColor(key, label) }
            return cell
        }

        private fun createSwatch(): LinearLayout {
            val cell = LinearLayout(this@TaskColorsActivity)
            cell.orientation = LinearLayout.VERTICAL
            cell.setPadding(px(8), px(8), px(8), px(8))
            cell.gravity = Gravity.CENTER

            val chip = View(this@TaskColorsActivity)
            chip.id = chipId
            chip.background = ColorDrawable(0xFFCCCCCC.toInt())
            chip.layoutParams = LinearLayout.LayoutParams(px(40), px(40)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }

            val label = TextView(this@TaskColorsActivity)
            label.id = labelId
            label.gravity = Gravity.CENTER
            label.textSize = 12f
            label.maxLines = 1
            label.ellipsize = TextUtils.TruncateAt.END
            label.setPadding(0, px(4), 0, 0)

            cell.addView(chip)
            cell.addView(
                label,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            return cell
        }
    }

    private inner class PresetAdapter : BaseAdapter() {
        override fun getCount(): Int = PRESET_COLORS.size
        override fun getItem(position: Int): Int = PRESET_COLORS[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: View(this@TaskColorsActivity)
            view.layoutParams = AbsListView.LayoutParams(px(30), px(30))
            view.background = ColorDrawable(PRESET_COLORS[position])
            return view
        }
    }

    companion object {
        private const val STATE_TAB = "currentTab"

        private val PRESET_COLORS = intArrayOf(
            0xFFD32F2F.toInt(), // red
            0xFFE64A19.toInt(), // deep orange
            0xFFF57C00.toInt(), // orange
            0xFFFBC02D.toInt(), // yellow
            0xFF689F38.toInt(), // light green
            0xFF388E3C.toInt(), // green
            0xFF00796B.toInt(), // teal
            0xFF1976D2.toInt(), // blue
            0xFF512DA8.toInt(), // deep purple
            0xFFC2185B.toInt(), // pink
            0xFF795548.toInt(), // brown
            0xFF607D8B.toInt()  // blue gray
        )
    }
}
