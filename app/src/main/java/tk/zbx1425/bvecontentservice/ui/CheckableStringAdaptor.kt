package tk.zbx1425.bvecontentservice.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckedTextView
import androidx.recyclerview.widget.RecyclerView
import java.io.Serializable


class CheckableStringAdaptor : RecyclerView.Adapter<CheckableStringAdaptor.ViewHolder>() {
    private val items: MutableList<StringBoolPair> = ArrayList()

    fun SetItems(list: Collection<String>) {
        items.clear()
        list.forEach { items.add(StringBoolPair(it, false)) }
        notifyDataSetChanged()
    }

    fun ClearItems() {
        items.clear()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_multiple_choice, parent, false))
    }

    override fun getItemCount(): Int {
        return items.size
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    fun GetSelected(): ArrayList<String> {
        val selected: ArrayList<String> = ArrayList()
        for (i in 0 until items.size) {
            if (items[i].second) {
                selected.add(items[i].first)
            }
        }
        return selected
    }

    data class StringBoolPair(val first: String, var second: Boolean) : Serializable

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val checkBox: CheckedTextView = itemView.findViewById(android.R.id.text1) as CheckedTextView
        fun bind(s: StringBoolPair?) {
            checkBox.text = s?.first
            if (s != null) checkBox.isChecked = s.second
            checkBox.setOnClickListener {
                checkBox.isChecked = !checkBox.isChecked
                s?.second = checkBox.isChecked
            }
        }
    }
}