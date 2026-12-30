package nl.mpcjanssen.simpletask.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageButton
import android.widget.TextView
import nl.mpcjanssen.simpletask.R

class SavedFilterAdapter(
    private val inflater: LayoutInflater,
    private val names: List<String>,
    private val onMore: (Int, View) -> Unit
) : BaseAdapter() {
    override fun getCount(): Int = names.size

    override fun getItem(position: Int): String = names[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: inflater.inflate(R.layout.saved_filter_item, parent, false)
        view.findViewById<TextView>(R.id.saved_filter_name).text = names[position]
        view.findViewById<ImageButton>(R.id.saved_filter_more).setOnClickListener { button ->
            onMore(position, button)
        }
        return view
    }
}
