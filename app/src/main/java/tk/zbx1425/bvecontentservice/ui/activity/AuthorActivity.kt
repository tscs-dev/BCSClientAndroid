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

package tk.zbx1425.bvecontentservice.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.api.model.AuthorMetadata
import tk.zbx1425.bvecontentservice.databinding.ActivityAuthorBinding
import tk.zbx1425.bvecontentservice.replaceView
import tk.zbx1425.bvecontentservice.ui.PackListAdapter
import tk.zbx1425.bvecontentservice.ui.component.DescriptionView
import tk.zbx1425.bvecontentservice.ui.component.MetadataView

class AuthorActivity : AppCompatActivity() {

    lateinit var binding: ActivityAuthorBinding

    lateinit var metadata: AuthorMetadata
    lateinit var listAdapter: PackListAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthorBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        val srcMetadata = MetadataManager.getAuthor(intent.getStringExtra("aid") ?: "")
        if (srcMetadata == null) {
            finish()
            return
        } else {
            metadata = srcMetadata
        }
        this.title = metadata.Name
        binding.textPackName.text = metadata.Name
        binding.authorMetadataPlaceholder.replaceView(MetadataView(this, metadata))
        binding.descriptionPlaceholder.replaceView(DescriptionView(this, metadata))
        val dataList = MetadataManager.getPacksByAuthor(metadata.ID)
            .sortedByDescending { it.Timestamp }
        listAdapter = PackListAdapter(this, dataList) { metadata ->
            val intent = Intent(this, PackDetailActivity::class.java)
            intent.putExtra("metadata", metadata)
            startActivity(intent)
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = listAdapter
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}