//  This file is part of BVE Content Service Client (BCSC).
//
//  BCSC is free software: you can redistribute it and/or modify
//  it under the terms of the GNU General Public License as published by
//  the Free Software Foundation, either version 3 of the License, or
//  (at your option) any later version.
//
//  BCSC is distributed in the hope that it will be useful,
//  but WITHOUT ANY WARRANTY; without even the implied warranty of
//  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//  GNU General Public License for more details.
//
//  You should have received a copy of the GNU General Public License
//  along with BCSC.  If not, see <https://www.gnu.org/licenses/>.

package tk.zbx1425.bvecontentservice.ui

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.widget.Filter
import android.widget.Filterable
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.core.view.marginBottom
import androidx.recyclerview.widget.RecyclerView
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.network.ImageLoader
import tk.zbx1425.bvecontentservice.io.network.UGCManager
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList

class PackListAdapter(
    private val context: Context, val values: List<PackageMetadata>,
    val onListItemClickListener: (PackageMetadata) -> Unit
) : RecyclerView.Adapter<PackListAdapter.PackListViewHolder>(), Filterable {
    var valuesFiltered: List<PackageMetadata> = values

    class PackListViewHolder(val rowView: View) : RecyclerView.ViewHolder(rowView) {
        val rootView = rowView.findViewById(R.id.rootView) as CardView
        val textTitle = rowView.findViewById<View>(R.id.textTitle) as TextView
        val textAuthor = rowView.findViewById(R.id.textAuthor) as TextView
        val textVersion = rowView.findViewById(R.id.textVersion) as TextView
        val textTimestamp = rowView.findViewById(R.id.textTimestamp) as TextView
        val imageView = rowView.findViewById(R.id.imageThumbnail) as ImageView
        val ugcLayout = rowView.findViewById(R.id.UGCLayout) as TableRow
        val textUGCView = rowView.findViewById(R.id.textUGCView) as TextView
        val textUGCDownload = rowView.findViewById(R.id.textUGCDownload) as TextView
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PackListViewHolder {
        val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        return PackListViewHolder(inflater.inflate(R.layout.listitem_route, parent, false))
    }

    override fun getItemCount(): Int {
        return valuesFiltered.count()
    }

    override fun onBindViewHolder(holder: PackListViewHolder, position: Int) {
        val metadata = valuesFiltered[position]
        /*
        holder.textTitle.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            0.24F * getPreference("fontSize", 100)
        )
        */
        val rootLayoutParams = holder.rootView.layoutParams as MarginLayoutParams
        rootLayoutParams.topMargin = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f,
            ApplicationContext.context.resources.displayMetrics).toInt()
        if (metadata.IsLocalNotIndexed) {
            holder.textVersion.visibility = View.GONE
            holder.textTimestamp.visibility = View.GONE
            holder.imageView.visibility = View.GONE
            holder.textAuthor.visibility = View.GONE
            if (metadata.IsFromChangeTrain && metadata.SourceChoose) {
                val res = holder.itemView.context.resources
                holder.textTitle.setPadding(40, 0, 0, 0)
                holder.textTitle.text = "→" + res.getString(R.string.text_switch_train) + ": " +
                        metadata.Name_SA.trim('(', ')', ' ')
                rootLayoutParams.topMargin = 0
            } else {
                holder.textTitle.setPadding(0, 0, 0, 0)
                holder.textTitle.text = metadata.Name
            }
            holder.ugcLayout.visibility = View.GONE
        } else {
            holder.textTitle.setPadding(0, 0, 0, 0)
            holder.textAuthor.visibility = View.VISIBLE
            holder.textAuthor.setTextColor(ContextCompat.getColor(ApplicationContext.context, android.R.color.tertiary_text_light))
            holder.textVersion.visibility = View.VISIBLE
            holder.textTimestamp.visibility = View.VISIBLE
            holder.textTitle.text = metadata.Name
            if (metadata.Origin == "") {
                holder.textAuthor.text = metadata.Author.Name
            } else {
                holder.textAuthor.text = metadata.Origin
            }
            if (metadata.IsUpdateAvailable) {
                holder.textVersion.text = String.format(
                    context.resources.getString(R.string.text_update_avail), metadata.Version.get()
                )
                holder.textVersion.setTextColor(Color.rgb(255, 140, 0))
            } else {
                holder.textVersion.text = metadata.Version.get()
                holder.textVersion.setTextColor(ContextCompat.getColor(ApplicationContext.context, android.R.color.tertiary_text_light))
            }
            holder.textTimestamp.text = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(metadata.Timestamp)
            if (metadata.Thumbnail != "") {
                holder.imageView.visibility = View.VISIBLE
                ImageLoader.setPackThumbImageAsync(holder.imageView, metadata)
            } else {
                holder.imageView.visibility = View.GONE
            }

            val ugcPopInfo = UGCManager.popInfoMap[metadata.ID]
            if (ugcPopInfo != null) {
                holder.ugcLayout.visibility = View.VISIBLE
                holder.textUGCView.text = ugcPopInfo.first.toString()
                holder.textUGCDownload.text = ugcPopInfo.second.toString()
            } else {
                holder.ugcLayout.visibility = View.GONE
            }
        }
        holder.rootView.layoutParams = rootLayoutParams
        holder.rowView.setOnClickListener {
            onListItemClickListener(metadata)
        }
    }

    override fun getFilter(): Filter {
        return object : Filter() {
            override fun performFiltering(constraint: CharSequence?): FilterResults {
                if (constraint == null || constraint == "") {
                    valuesFiltered = values
                } else {
                    val filteredList: ArrayList<PackageMetadata> = ArrayList()
                    for (metadata in values) {
                        if (metadata.searchAssistName.contains(
                                constraint.toString()
                                    .lowercase(Locale.US)
                            )
                        ) {
                            filteredList.add(metadata)
                        }
                    }
                    valuesFiltered = filteredList
                }
                val result = FilterResults()
                result.values = valuesFiltered
                return result
            }

            override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                valuesFiltered = results?.values as List<PackageMetadata>
                notifyDataSetChanged()
            }
        }
    }
}