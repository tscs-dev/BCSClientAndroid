package tk.zbx1425.bvecontentservice.ui.activity

import android.content.DialogInterface
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.databinding.ActivitySwitchTrainBinding
import tk.zbx1425.bvecontentservice.io.PackListManager
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.hThread
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.pkg.TrainSwitchManager
import tk.zbx1425.bvecontentservice.io.pkg.ZipPackage
import tk.zbx1425.bvecontentservice.ui.CheckableStringAdaptor
import tk.zbx1425.bvecontentservice.ui.PackListAdapter

class SwitchTrainActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySwitchTrainBinding

    private lateinit var routePkgMetadata: PackageMetadata
    private lateinit var routeZipPackage: ZipPackage
    private var trainPkgMetadata: PackageMetadata? = null
    private var trainZipPackage: ZipPackage? = null

    private lateinit var trainPackListAdapter: PackListAdapter
    private lateinit var trainListAdapter: CheckableStringAdaptor

    private var operationThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySwitchTrainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)

        routePkgMetadata = intent.getSerializableExtra("metadata") as PackageMetadata
        val routePackFile = if (routePkgMetadata.IsLocalNotIndexed) {
            PackLocalManager.getLocalPackByID(routePkgMetadata.File_REL)
        } else {
            PackLocalManager.getLocalPackByID(routePkgMetadata.ID)
        }
        if (routePackFile == null) {
            showAlert(R.string.info_pack_invalid_title, R.string.info_pack_invalid) { _, _ -> finish() }
            return
        }
        try {
            routeZipPackage = ZipPackage(routePackFile.absolutePath)
        } catch (ex: Exception) {
            Log.w("SwitchTrain", ex.toString())
            showAlert(R.string.info_pack_invalid_title, R.string.info_pack_invalid) { _, _ -> finish() }
            return
        }
        if (routePkgMetadata.DisallowSwitchTrain) {
            showAlert(R.string.info_pack_invalid_title, R.string.info_pack_disallow_switch) { _, _ -> finish() }
            return
        } else if (!routeZipPackage.IsHmmsimPack) {
            showAlert(R.string.info_pack_invalid_title, R.string.info_pack_invalid) { _, _ -> finish() }
            return
        }

        trainPackListAdapter = PackListAdapter(this, arrayListOf()) { metadata ->
            val trainPackFile = if (metadata.IsLocalNotIndexed) {
                PackLocalManager.getLocalPackByID(metadata.File_REL)
            } else {
                PackLocalManager.getLocalPackByID(metadata.ID)
            }
            if (trainPackFile != null) {
                trainZipPackage = null
                try {
                    trainZipPackage = ZipPackage(trainPackFile.absolutePath)
                } catch (ex: Exception) {
                    Log.w("SwitchTrain", ex.toString())
                }
                if (trainZipPackage == null) {
                    showAlert(R.string.info_pack_invalid_title, R.string.info_pack_invalid, null)
                    trainPkgMetadata = null
                } else if (metadata.DisallowSwitchTrain) {
                    showAlert(R.string.info_pack_invalid_title, R.string.info_pack_disallow_switch, null)
                    trainPkgMetadata = null
                } else if (trainZipPackage!!.IsHmmsimPack) {
                    trainPkgMetadata = metadata
                    trainListAdapter.SetItems(trainZipPackage!!.TrainNames)
                } else {
                    showAlert(R.string.info_pack_invalid_title, R.string.info_pack_invalid, null)
                    trainPkgMetadata = null
                }
                updateUI()
            }
        }
        binding.listTrainPackage.layoutManager = LinearLayoutManager(this)
        binding.listTrainPackage.adapter = trainPackListAdapter
        binding.listTrainPackage.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.HORIZONTAL))

        trainListAdapter = CheckableStringAdaptor()
        binding.listTrain.layoutManager = LinearLayoutManager(this)
        binding.listTrain.adapter = trainListAdapter
        binding.listTrain.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.HORIZONTAL))

        binding.btnResetTrainPackage.setOnClickListener {
            trainPkgMetadata = null
            updateUI()
        }

        binding.btnStart.setOnClickListener {
            if (trainZipPackage == null) return@setOnClickListener
            val selectedTrains = trainListAdapter.GetSelected()
            if (selectedTrains.size == 0) {
                showAlert(null, R.string.info_train_none_selected, null)
                return@setOnClickListener
            }

            val requiredSize = (trainZipPackage!!.ExtractedSize + routeZipPackage.ExtractedSize) * 2
            val availableSize = PackLocalManager.getAvailStorageSize()
            if (requiredSize > availableSize) {
                val builder = AlertDialog.Builder(this)
                builder.setTitle(R.string.info_insufficient_storage_title)
                builder.setMessage(
                    String.format(
                        resources.getString(R.string.info_insufficient_storage),
                        requiredSize / 1024 / 1024, availableSize / 1024 / 1024
                    )
                )
                builder.setPositiveButton(android.R.string.ok, null)
                builder.show()
                return@setOnClickListener
            }

            binding.layoutSwitchTrainProgress.visibility = View.VISIBLE
            binding.layoutSwitchTrainOption.visibility = View.GONE
            binding.btnFinish.isEnabled = false

            val targetFile = PackLocalManager.getLocalFileForChangeTrain(routePkgMetadata, selectedTrains)

            operationThread = hThread {
                try {
                    TrainSwitchManager.RunTask(routeZipPackage, trainZipPackage!!, selectedTrains, targetFile, {
                        runOnUiThread { binding.textProgressSwitchTrain.text = it }
                    }, {
                        runOnUiThread {
                            if (it > 0) {
                                binding.progressSwitchTrain.isIndeterminate = false
                                binding.progressSwitchTrain.progress = Math.max(Math.min((it * 100).toInt(), 100), 0)
                            } else {
                                binding.progressSwitchTrain.isIndeterminate = true
                            }
                        }
                    })
                    runOnUiThread {
                        PackListManager.populate()
                    }
                    operationThread = null
                    runOnUiThread {
                        binding.progressSwitchTrain.isIndeterminate = false
                        binding.progressSwitchTrain.progress = 100
                        binding.textProgressSwitchTrain.text = "完成。\nDone."
                        binding.btnFinish.isEnabled = true
                    }
                } catch (ex: Exception) {
                    runOnUiThread {
                        binding.progressSwitchTrain.isIndeterminate = false
                        binding.progressSwitchTrain.progress = 0
                        binding.textProgressSwitchTrain.text = "发生错误：\nError:\n" + ex.stackTraceToString()
                        binding.btnFinish.isEnabled = true
                    }
                }
            }
            operationThread!!.start()
        }

        binding.btnFinish.setOnClickListener {
            finish()
        }

        updateUI()
    }

    fun showAlert(@StringRes titleId: Int?, @StringRes messageId: Int, listener: DialogInterface.OnClickListener?) {
        val builder = AlertDialog.Builder(this)
        if (titleId != null) builder.setTitle(titleId)
        builder.setMessage(messageId)
        builder.setPositiveButton(android.R.string.ok, listener)
        if (listener != null) builder.setCancelable(false)
        builder.show()
    }

    fun updateUI() {
        binding.textRoutePkg.text = routePkgMetadata.Name
        if (trainPkgMetadata == null) {
            trainPackListAdapter.valuesFiltered = PackListManager.localList.filter {
                !it.IsFromChangeTrain
            }
            trainListAdapter.ClearItems()
            binding.btnResetTrainPackage.visibility = View.GONE
            binding.btnStart.isEnabled = false
            (binding.listTrainPackage.layoutParams as LinearLayout.LayoutParams).height = LinearLayout.LayoutParams.MATCH_PARENT
            (binding.listTrain.layoutParams as LinearLayout.LayoutParams).height = LinearLayout.LayoutParams.WRAP_CONTENT
        } else {
            trainPackListAdapter.valuesFiltered = arrayListOf(trainPkgMetadata!!)
            binding.btnResetTrainPackage.visibility = View.VISIBLE
            binding.btnStart.isEnabled = true
            (binding.listTrainPackage.layoutParams as LinearLayout.LayoutParams).height = LinearLayout.LayoutParams.WRAP_CONTENT
            (binding.listTrain.layoutParams as LinearLayout.LayoutParams).height = LinearLayout.LayoutParams.MATCH_PARENT
        }
        trainPackListAdapter.notifyDataSetChanged()
    }

    override fun onSupportNavigateUp(): Boolean {
        confirmExit()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK) {
            confirmExit()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun confirmExit() {
        if (operationThread != null) {
            val builder = AlertDialog.Builder(this)
            builder.setMessage(R.string.info_ongoing_operation)
            builder.setPositiveButton(android.R.string.yes) { _, _ ->
                operationThread!!.interrupt()
                TrainSwitchManager.clearCache()
                finish()
            }
            builder.setNegativeButton(android.R.string.no, null)
            builder.show()
        } else if (trainPkgMetadata != null) {
            trainPkgMetadata = null
            updateUI()
        } else {
            finish()
        }
    }
}