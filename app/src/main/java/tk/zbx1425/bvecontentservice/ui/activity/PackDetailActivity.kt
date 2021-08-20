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

import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.AppBarLayout
import tk.zbx1425.bvecontentservice.*
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.databinding.ActivityPackDetailBinding
import tk.zbx1425.bvecontentservice.io.PackListManager
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.hThread
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.ImageLoader
import tk.zbx1425.bvecontentservice.io.network.PackDownloadManager
import tk.zbx1425.bvecontentservice.io.network.UGCManager
import tk.zbx1425.bvecontentservice.io.network.telemetry.PackageRemoveTelemetryEvent
import tk.zbx1425.bvecontentservice.ui.component.DescriptionView
import tk.zbx1425.bvecontentservice.ui.component.MetadataView
import java.util.*
import kotlin.math.abs


class PackDetailActivity : AppCompatActivity() {

    lateinit var binding: ActivityPackDetailBinding
    lateinit var progressAnimator: ObjectAnimator

    var isDownloadBtnShown: Boolean = false
    lateinit var metadata: PackageMetadata

    var lastProgressTime: Long = 0
    var lastProgressByte: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPackDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        //region Uninteresting silly one-by-one content setting, ungraceful
        if (intent.getSerializableExtra("metadata") == null) {
            finish()
            return
        }
        metadata = intent.getSerializableExtra("metadata") as PackageMetadata
        binding.toolbarLayout.title = metadata.Name
        binding.textPackName.text = metadata.Name
        /* textPackName.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            0.24F * getPreference("fontSize", 100)
        ) */

        binding.appBar.addOnOffsetChangedListener(object : AppBarLayout.OnOffsetChangedListener {
            override fun onOffsetChanged(appBarLayout: AppBarLayout, verticalOffset: Int) {
                if (abs(verticalOffset) >= appBarLayout.totalScrollRange) {
                    if (!isDownloadBtnShown) {
                        invalidateOptionsMenu()
                        isDownloadBtnShown = true
                    }
                } else if (isDownloadBtnShown) {
                    invalidateOptionsMenu()
                    isDownloadBtnShown = false
                }
            }
        })
        progressAnimator = ObjectAnimator.ofInt(binding.downloadProgress, "progress", 0)
        PackDownloadManager.setHandler(metadata, {
            updateUI()
            if (it) runOnUiThread { PackListManager.populate() }
        }, { bytesDownloaded: Long, bytesTotal: Long ->
            if (!this.isFinishing) runOnUiThread {
                if (bytesDownloaded == lastProgressByte) return@runOnUiThread
                if (lastProgressTime > 0) {
                    binding.downloadSpeed.text = String.format(
                        "%s/s",
                        android.text.format.Formatter.formatShortFileSize(
                            this@PackDetailActivity,
                            (bytesDownloaded - lastProgressByte) * 1000 / (System.currentTimeMillis() - lastProgressTime)
                        )
                    )
                } else {
                    binding.downloadSpeed.text = "..."
                }
                lastProgressTime = System.currentTimeMillis()
                lastProgressByte = bytesDownloaded
                progressAnimator.setIntValues(if (bytesTotal > 0) {
                    (bytesDownloaded * 1000 / bytesTotal).toInt()
                } else {
                    0
                })
                progressAnimator.duration = 4000
                progressAnimator.interpolator = DecelerateInterpolator()
                progressAnimator.cancel()
                progressAnimator.start()
            }
        })
        updateUI()
        val packMetadataView = MetadataView(this, metadata, object : View.OnClickListener {
            override fun onClick(v: View?) {
                val intent = Intent(this@PackDetailActivity, AuthorActivity::class.java)
                intent.putExtra("aid", metadata.Author.ID)
                startActivity(intent)
            }
        })
        binding.packMetadataPlaceholder.replaceView(packMetadataView)
        binding.sourceMetadataPlaceholder.replaceView(MetadataView(this, metadata.Source))
        //indexMetadataPlaceholder.replaceView(MetadataView(this, metadata.Source.Index))
        //binding.appMetadataPlaceholder.replaceView((MetadataView(this)))
        binding.noticePlaceholder.replaceView(DescriptionView(this, metadata.DevSpec))
        ImageLoader.setPackImageAsync(binding.thumbnailView, metadata, false)

        val description = if (metadata.IsLocalNotIndexed) {
            if (metadata.IsFromChangeTrain) {
                resources.getString(R.string.text_package_switch_train)
            } else if (metadata.SourceChoose) {
                resources.getString(R.string.text_package_bcs_install)
            } else {
                resources.getString(R.string.text_package_self_install)
            }
        } else {
            metadata.Description
        }
        binding.descriptionPlaceholder.replaceView(DescriptionView(this, description, metadata.Source))

        if (metadata.IsLocalNotIndexed) {
            binding.ugcButton.visibility = View.GONE
            binding.layoutSourceInfo.visibility = View.GONE
        } else {
            Thread {
                try {
                    val url = UGCManager.getURL(metadata, "query") ?: return@Thread
                    val response = HttpHelper.fetchObject(url) ?: return@Thread
                    val viewCount = response.getString("VIEW")
                    val downloadCount = response.getString("DOWNLOAD")
                    runOnUiThread {
                        binding.textUGCView.text = viewCount
                        binding.textUGCDownload.text = downloadCount
                        binding.UGCLayout.visibility = View.VISIBLE
                    }
                } catch (ex: Exception) {/*Pretty normal for the network to fail, isn't it?*/
                }
            }.start()

            UGCManager.runActionAsync(metadata, "view")
            if (UGCManager.getActiveUGCServer() == null) {
                binding.ugcButton.visibility = View.GONE
            }
            binding.ugcButton.setOnClickListener {
                val intent = Intent(this as Context, UGCActivity::class.java)
                intent.putExtra("metadata", metadata)
                startActivity(intent)
            }
        }

        binding.fab.setOnClickListener { onButtonClick() }
        binding.downloadButton.setOnClickListener { onButtonClick() }
        binding.switchTrainButton.setOnClickListener {
            val intent = Intent(this as Context, SwitchTrainActivity::class.java)
            intent.putExtra("metadata", metadata)
            startActivity(intent)
        }
    }

    override fun onDestroy() {
        if (::metadata.isInitialized) {
            PackDownloadManager.setHandler(metadata, null, null)
        }
        Log.d("BCSUI", "Activity Destroyed")
        super.onDestroy()
    }

    private fun onButtonClick() {
        if (metadata.IsLocalNotIndexed) {
            val dlgAlert = AlertDialog.Builder(this)
            dlgAlert.setNegativeButton(android.R.string.no, null)
            dlgAlert.setCancelable(true)
            dlgAlert.setTitle(R.string.app_name)
            dlgAlert.setMessage(
                String.format(
                    resources.getString(R.string.alert_remove),
                    metadata.Name
                )
            )
            dlgAlert.setPositiveButton(android.R.string.yes) { _: DialogInterface, i: Int ->
                if (i == DialogInterface.BUTTON_POSITIVE) {
                    PackLocalManager.removeLocalPacks(metadata.File_REL)
                    PackageRemoveTelemetryEvent(metadata.VSID).send()
                    PackListManager.populate()
                    finish()
                }
            }
            dlgAlert.create().show()
            return
        }

        Log.i("BCSUi", "startDownload called")
        val dlgAlert = AlertDialog.Builder(this)
        dlgAlert.setNegativeButton(android.R.string.no, null)
        dlgAlert.setCancelable(true)
        dlgAlert.setTitle(R.string.app_name)
        updateUI()
        if (PackLocalManager.hasLocalFile(metadata) && !metadata.IsUpdateAvailable) {
            dlgAlert.setMessage(String.format(resources.getString(R.string.alert_remove), metadata.Name))
            dlgAlert.setPositiveButton(android.R.string.yes) { _: DialogInterface, i: Int ->
                if (i == DialogInterface.BUTTON_POSITIVE) {
                    PackLocalManager.removeLocalPacks(metadata.ID)
                    PackageRemoveTelemetryEvent(metadata.VSID).send()
                    PackListManager.populate()
                    finish()
                }
            }
            dlgAlert.create().show()
        } else if (PackDownloadManager.isDownloading(metadata)) {
            dlgAlert.setMessage(String.format(resources.getString(R.string.alert_abort), metadata.Name))
            dlgAlert.setPositiveButton(android.R.string.yes) { _: DialogInterface, i: Int ->
                if (i == DialogInterface.BUTTON_POSITIVE) {
                    PackDownloadManager.abortDownload(metadata)
                    Toast.makeText(
                        ApplicationContext.context, String.format(resources.getString(R.string.info_download_aborted), metadata.VSID),
                        Toast.LENGTH_SHORT
                    ).show()
                    updateUI()
                }
            }
            dlgAlert.create().show()
        } else {
            val sourceChoose : Boolean = metadata.SourceChoose && getPreference("chooseSource", true)
            if (metadata.AutoOpen || metadata.NoFile || metadata.GuidedDownload || sourceChoose) {
                if (metadata.NoFile) UGCManager.runActionAsync(metadata, "download")
                val intent = Intent(this as Context, ForceViewActivity::class.java)
                intent.putExtra("metadata", metadata)
                startActivityForResult(intent, 9376)
            } else {
                startDownload(metadata.File)
            }
        }
    }

    private fun startDownload(url: String, referer: String? = null, cookie: String? = null) {
        UGCManager.runActionAsync(metadata, "download")
        if (metadata.DevSpec.Throttle < 0) {
            binding.downloadProgress.secondaryProgress = 0
            binding.downloadButton.text = resources.getString(R.string.text_downloading)
            hThread {
                Thread.sleep(Random().nextInt(5000) + 5000L)
                runOnUiThread {
                    Toast.makeText(
                        ApplicationContext.context, String.format(
                            resources.getText(R.string.info_download_failed).toString(),
                            metadata.VSID, 1514
                        ), Toast.LENGTH_SHORT
                    ).show()
                    updateUI()
                }
            }.start()
            return
        }
        if (metadata.IsUpdateAvailable) PackLocalManager.removeLocalPacks(metadata.ID)
        if (PackDownloadManager.startDownload(metadata, url, referer, cookie)) {
            setResult(Activity.RESULT_OK, null)
            lastProgressByte = 0L
            lastProgressTime = 0L
            updateUI()
        } else {
            Toast.makeText(
                ApplicationContext.context, ApplicationContext.context.resources.getString(
                    R.string.info_download_start_failed
                ), Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 9376 && resultCode == Activity.RESULT_OK) {
            startDownload(
                data?.getStringExtra("url") ?: metadata.File,
                data?.getStringExtra("referer"), data?.getStringExtra("cookie")
            )
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun updateUI() {
        Log.i("BCSUI", "PackDetail UI Updating")
        runOnUiThread {
            binding.downloadButton.text =
                if (PackDownloadManager.isDownloading(metadata)) {
                    binding.downloadProgress.secondaryProgress = 0
                    resources.getString(R.string.text_downloading)
                } else if (PackLocalManager.hasLocalFile(metadata)) {
                    binding.downloadProgress.secondaryProgress = 1000
                    resources.getString(R.string.text_remove)
                } else {
                    binding.downloadProgress.secondaryProgress = 0
                    if (metadata.NoFile) {
                        resources.getString(R.string.text_goto_download)
                    } else {
                        if (metadata.IsUpdateAvailable) {
                            String.format(
                                resources.getString(R.string.text_update),
                                metadata.FileSize
                            )
                        } else {
                            String.format(
                                resources.getString(R.string.text_download),
                                metadata.FileSize
                            )
                        }
                    }
                }
            if (!PackDownloadManager.isDownloading(metadata)) {
                binding.downloadButton.gravity = Gravity.CENTER
                binding.downloadSpeed.visibility = View.GONE
                binding.downloadProgress.clearAnimation()
                progressAnimator.cancel()
                binding.downloadProgress.progress = 0
            } else {
                binding.downloadButton.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                binding.downloadSpeed.visibility = View.VISIBLE
            }
            if (PackLocalManager.hasLocalFile(metadata) && !metadata.IsFromChangeTrain && isInternetAvailable(this)) {
                binding.switchTrainButton.visibility = View.VISIBLE
            } else {
                binding.switchTrainButton.visibility = View.GONE
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        val inflater = menuInflater
        inflater.inflate(R.menu.menu_pack_detail, menu)
        val item: MenuItem = menu!!.findItem(R.id.action_download)
        if (!isDownloadBtnShown) item.isVisible = false
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_download -> {
                onButtonClick()
            }
        }
        return super.onOptionsItemSelected(item)
    }
}