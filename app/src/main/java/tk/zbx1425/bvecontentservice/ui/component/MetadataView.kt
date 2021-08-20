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

package tk.zbx1425.bvecontentservice.ui.component

import android.content.Context
import android.text.Html
import android.text.Spanned
import android.view.View
import android.widget.TableLayout
import tk.zbx1425.bvecontentservice.BuildConfig
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.model.AuthorMetadata
import tk.zbx1425.bvecontentservice.api.model.IndexMetadata
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.api.model.SourceMetadata
import tk.zbx1425.bvecontentservice.databinding.ViewMetadataBinding
import java.text.SimpleDateFormat
import java.util.*

class MetadataView : TableLayout {

    var binding: ViewMetadataBinding

    constructor(context: Context) : super(context) {
        View.inflate(context, R.layout.view_metadata, this)
        binding = ViewMetadataBinding.bind(this)
        binding.rowID.visibility = View.GONE
        binding.textVersion.text = BuildConfig.VERSION_NAME + " " + BuildConfig.BUILD_TYPE
        binding.textDate.text = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            .format(BuildConfig.BUILD_TIME)
    }

    constructor(
        context: Context, metadata: PackageMetadata,
        clickListener: OnClickListener? = null
    ) : this(context) {
        binding.rowAPIURL.visibility = View.GONE
        binding.rowMaintainer.visibility = View.GONE
        binding.textName.visibility = View.GONE
        binding.rowID.visibility = View.VISIBLE
        binding.textID.text = metadata.ID
        binding.textVersion.text = metadata.Version.get()
        binding.textDate.text = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .format(metadata.Timestamp)
        if (metadata.IsLocalNotIndexed) {
            binding.rowDate.visibility = View.GONE
            binding.rowVersion.visibility = View.GONE
            binding.rowAuthor.visibility = View.GONE
            binding.rowContact.visibility = View.GONE
        }
        if (metadata.Origin == "") {
            binding.textAuthor.text = linkedText(metadata.Author.Name)
            binding.textAuthor.setOnClickListener(clickListener)
        } else {
            binding.textAuthor.text = metadata.Origin
            binding.rowUploader.visibility = View.VISIBLE
            binding.textUploader.text = linkedText(metadata.Author.Name)
            binding.textUploader.setOnClickListener(clickListener)
        }
        binding.textContact.text = metadata.Author.ID
        if (metadata.Homepage == "" && metadata.Author.Homepage == "") {
            binding.rowHomepage.visibility = View.GONE
        } else if (metadata.Homepage == "") {
            binding.textHomepage.text = metadata.Author.Homepage
            binding.textHomepage2.visibility = View.GONE
        } else if (metadata.Author.Homepage == "") {
            binding.textHomepage.text = metadata.Homepage
            binding.textHomepage2.visibility = View.GONE
        } else if (metadata.Homepage == metadata.Author.Homepage) {
            binding.textHomepage.text = metadata.Homepage
            binding.textHomepage2.visibility = View.GONE
        } else {
            binding.textHomepage.text = metadata.Homepage
            binding.textHomepage2.text = metadata.Author.Homepage
        }
    }

    constructor(context: Context, metadata: AuthorMetadata) : this(context) {
        binding.rowID.visibility = View.GONE
        binding.rowAPIURL.visibility = View.GONE
        binding.rowMaintainer.visibility = View.GONE
        binding.textName.visibility = View.GONE
        binding.rowAuthor.visibility = View.GONE
        binding.rowVersion.visibility = View.GONE
        binding.rowDate.visibility = View.GONE
        binding.textContact.text = metadata.ID
        binding.textHomepage2.visibility = View.GONE
        if (metadata.Homepage == "") {
            binding.rowHomepage.visibility = View.GONE
        } else {
            binding.textHomepage.text = metadata.Homepage
        }
    }

    constructor(context: Context, metadata: SourceMetadata) : this(context) {
        binding.rowID.visibility = View.GONE
        binding.rowVersion.visibility = View.GONE
        binding.rowAuthor.visibility = View.GONE
        binding.rowDate.visibility = View.GONE
        //rowAPIURL.visibility = View.VISIBLE
        binding.rowAPIURL.visibility = View.GONE
        binding.rowMaintainer.visibility = View.VISIBLE
        binding.textAPIURL.text = metadata.APIURL
        binding.textName.text = metadata.Name
        binding.textMaintainer.text = metadata.Author
        binding.textContact.text = metadata.Contact
        binding.textHomepage2.visibility = View.GONE
        if (metadata.Homepage == "") {
            binding.rowHomepage.visibility = View.GONE
        } else {
            binding.textHomepage.text = metadata.Homepage
        }
    }

    constructor(context: Context, metadata: IndexMetadata) : this(context) {
        binding.rowID.visibility = View.GONE
        binding.rowVersion.visibility = View.GONE
        binding.rowAuthor.visibility = View.GONE
        binding.rowDate.visibility = View.GONE
        //rowAPIURL.visibility = View.VISIBLE
        binding.rowAPIURL.visibility = View.GONE
        binding.rowMaintainer.visibility = View.VISIBLE
        binding.textAPIURL.text = metadata.APIURL
        binding.textName.text = metadata.Name
        binding.textMaintainer.text = metadata.Author
        binding.textContact.text = metadata.Contact
        binding.textHomepage2.visibility = View.GONE
        if (metadata.Homepage == "") {
            binding.rowHomepage.visibility = View.GONE
        } else {
            binding.textHomepage.text = metadata.Homepage
        }
    }

    private fun linkedText(text: String): Spanned {
        return if (android.os.Build.VERSION.SDK_INT > 24) {
            Html.fromHtml(
                String.format(
                    "<a href='#'>%s</a>",
                    Html.escapeHtml(text)
                ), Html.FROM_HTML_MODE_COMPACT
            )
        } else {
            Html.fromHtml(
                String.format(
                    "<a href='#'>%s</a>",
                    Html.escapeHtml(text)
                )
            )
        }
    }

}