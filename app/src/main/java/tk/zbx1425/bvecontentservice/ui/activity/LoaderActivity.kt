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

import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.azhon.appupdate.listener.OnButtonClickListener
import tk.zbx1425.bvecontentservice.*
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.api.Version
import tk.zbx1425.bvecontentservice.io.PackListManager
import tk.zbx1425.bvecontentservice.io.hThread
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.PackDownloadManager
import tk.zbx1425.bvecontentservice.io.network.UGCManager
import tk.zbx1425.bvecontentservice.io.network.telemetry.StartupTelemetryEvent
import java.util.*
import kotlin.system.exitProcess


class LoaderActivity : AppCompatActivity() {

    @Volatile
    var errorCount = 0
    lateinit var adapter: ArrayAdapter<String>
    val adapterData: ArrayList<String> = ArrayList()
    val errorList: ArrayList<String> = ArrayList()

    lateinit var continueButton: Button
    lateinit var stepLog: ListView
    lateinit var progressBar: ProgressBar
    lateinit var currentStep: TextView


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (getPreference("showLoadLog", false)) {
            setContentView(R.layout.activity_loader)
        } else {
            // supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(R.layout.activity_loader_production)
            supportActionBar?.hide()
        }
        continueButton = findViewById(R.id.continueButton)
        stepLog = findViewById(R.id.stepLog)
        progressBar = findViewById(R.id.progressBar)
        currentStep = findViewById(R.id.currentStep)
        continueButton.visibility = View.GONE
        adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1, adapterData
        )
        stepLog.adapter = adapter
        continueButton.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
        }
        val fetchThread = hThread {
            Log.i("BCSFetch", "Fetch started")
            if (!getPreference("useIndexServer", true)) {
                val sourceServers =
                    getPreference("sourceServers", resources.getString(R.string.default_src))
                        .split("\n")
                MetadataManager.fetchMetadataBySource(sourceServers) { message ->
                    runOnUiThread { progress(message) }
                }
            } else {
                /*val indexServers = getPreference(
                    "indexServers", resources.getString(R.string.default_index)
                ).split("\n")*/
                val indexServers = resources.getString(R.string.default_index).split("\n")
                MetadataManager.fetchMetadata(indexServers) { message ->
                    runOnUiThread { progress(message) }
                }
            }
            runOnUiThread { progress("Fetching popularity sequence...") }
            UGCManager.fetchPopSequence()
            Log.i("BCSFetch", "Fetch finished")
            StartupTelemetryEvent().send()
            runOnUiThread {
                progress("Populating PackListManager...")
                val updateCnt = PackListManager.populate()
                progress("Pack List is ready. Thank you!")
                progressBar.visibility = View.GONE
                val dlgAlert = AlertDialog.Builder(this)
                dlgAlert.setTitle(R.string.app_name)
                if (errorCount > 0) {
                    adapterData.add("")
                    adapterData.add("Encountered " + errorList.count() + " Errors:")
                    adapterData.addAll(errorList)
                    currentStep.text = String.format(
                        resources.getString(R.string.fetch_error_message),
                        errorList.count()
                    )
                    adapter.notifyDataSetChanged()
                    currentStep.setTextColor(Color.RED)
                    continueButton.visibility = View.VISIBLE
                    stepLog.visibility = View.VISIBLE
                }
                com.azhon.appupdate.util.ApkUtil.deleteOldApk(this,
                    "${externalCacheDir?.path}/HmmsimRoutesUpdate.apk")
                if (MetadataManager.updateMetadata != null && MetadataManager.updateMetadata!!.Version > Version(BuildConfig.VERSION_NAME)) {
                    val updateMeta = MetadataManager.updateMetadata!!
                    val manager = com.azhon.appupdate.manager.DownloadManager.Builder(this).run {
                        apkUrl(updateMeta.File)
                        apkName("HmmsimRoutesUpdate.apk")
                        smallIcon(R.mipmap.ic_launcher)
                        apkVersionName(updateMeta.Version.get())
                        apkVersionCode(Int.MAX_VALUE)
                        apkDescription(updateMeta.Description)
                        dialogButtonTextColor(Color.WHITE)
                        forcedUpgrade(updateMeta.Force)
                        onButtonClickListener(object : OnButtonClickListener {
                            override fun onButtonClick(id: Int) {
                                if (id == OnButtonClickListener.CANCEL) {
                                    if (updateMeta.Force) {
                                        exitProcess(0)
                                    } else if (errorCount == 0) {
                                        callMainActivity()
                                    }
                                } else if (id == OnButtonClickListener.UPDATE) {
                                    adapterData.add("")
                                    adapterData.add(resources.getString(R.string.info_update_start))
                                    currentStep.text = resources.getString(R.string.info_update_start)
                                    progressBar.visibility = View.VISIBLE
                                    adapter.notifyDataSetChanged()
                                    continueButton.visibility = View.GONE
                                }
                            }
                        })
                        build()
                    }
                    if (!isFinishing) {
                        manager.download()
                    }
                } else if (updateCnt > 0) {
                    dlgAlert.setMessage(String.format(resources.getString(R.string.info_update_pack), updateCnt))
                    dlgAlert.setCancelable(false)
                    dlgAlert.setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                        if (errorCount == 0) {
                            callMainActivity()
                        }
                    }
                    if (!isFinishing) {
                        dlgAlert.create().show()
                    }
                } else if (errorCount == 0) {
                    if (getPreference("showLoadLog", false)) {
                        continueButton.visibility = View.VISIBLE
                    } else {
                        callMainActivity()
                    }
                }
            }
        }
        MetadataManager.cleanUp()
        if (!isInternetAvailable(this)) {
            MetadataManager.initialized = true
            PackListManager.populate()
            progressBar.visibility = View.GONE
            currentStep.text = resources.getString(R.string.info_no_network)
            val dlgAlert = AlertDialog.Builder(this)
            dlgAlert.setCancelable(false)
            dlgAlert.setTitle(R.string.app_name)
            dlgAlert.setMessage(R.string.info_no_network)
            dlgAlert.setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int ->
                callMainActivity()
            }
            dlgAlert.create().show()
            return
        }
        fetchThread.start()
    }

    fun callMainActivity() {
        val appLinkAction = intent.action
        val appLinkData = intent.data

        val intent = Intent(this, MainActivity::class.java)
        if (Intent.ACTION_VIEW == appLinkAction) {
            intent.action = Intent.ACTION_VIEW
            intent.data = appLinkData
        }
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
        startActivity(intent)
        finish()
    }

    fun progress(message: String) {
        currentStep.text = message
        adapterData.add(message)
        if ("ERROR" in message) {
            errorCount++
            errorList.add(message)
            Log.e("BCSFetch", message)
        } else {
            Log.d("BCSFetch", message)
        }
        adapter.notifyDataSetChanged()
    }
}