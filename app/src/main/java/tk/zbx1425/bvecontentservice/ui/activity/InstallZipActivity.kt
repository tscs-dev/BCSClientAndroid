package tk.zbx1425.bvecontentservice.ui.activity

import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import io.sentry.Sentry
import net.lingala.zip4j.exception.ZipException
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.databinding.ActivityLoaderProductionBinding
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.pkg.ZipPackage
import java.io.File


class InstallZipActivity : AppCompatActivity() {

    lateinit var binding: ActivityLoaderProductionBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoaderProductionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.continueButton.visibility = View.GONE

        val appLinkData = intent.data
        if (appLinkData == null) {
            finish()
            return
        }
        Log.w("InstallZip", appLinkData.toString())
        val zipFile = if (appLinkData.scheme == "content") {
            val rawStr = appLinkData.host + appLinkData.path
            if (rawStr.startsWith("com.tencent.mobileqq.fileprovider/external_files")) {
                File(rawStr.substring("com.tencent.mobileqq.fileprovider/external_files".length))
            } else if (rawStr.startsWith("com.tencent.mm.external.fileprovider/external")) {
                File(rawStr.substring("com.tencent.mm.external.fileprovider/external".length))
            } else if (rawStr.contains("storage/emulated/0")) {
                File(rawStr.substring(rawStr.indexOf("storage/emulated/0")))
            } else {
                null
            }
        } else {
            appLinkData.path?.run { File(this) }
        }

        if (zipFile == null) {
            finish()
            return
        }
        Log.w("InstallZip", zipFile.absolutePath)

        try {
            val zipPack = ZipPackage(zipFile.absolutePath)
            if (!zipPack.IsHmmsimPack) {
                showAlert(R.string.info_pack_invalid_title,
                    resources.getString(R.string.info_pack_invalid) + "\nNot a Hmmsim Package." +
                            appLinkData.toString() + "\n" + zipPack.StateStr
                ) { _, _ -> finish() }
                return
            }
            val newFile = File(PackLocalManager.hmmDir, zipFile.name)
            if (!newFile.exists()) {
                zipFile.renameTo(newFile)
                Toast.makeText(
                    ApplicationContext.context,
                    R.string.info_pack_install_succeed,
                    Toast.LENGTH_LONG
                ).show()
                finish()
                return
            } else {
                val builder = AlertDialog.Builder(this)
                builder.setMessage(R.string.info_pack_exists_same_name)
                builder.setPositiveButton(android.R.string.yes) { _, _ ->
                    newFile.delete()
                    zipFile.renameTo(newFile)
                    Toast.makeText(
                        ApplicationContext.context,
                        R.string.info_pack_install_succeed,
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                }
                builder.setNegativeButton(android.R.string.no) { _, _ ->
                    finish()
                }
                builder.setCancelable(false)
                builder.show()
                return
            }
        } catch (ex: ZipException) {
            Log.w("InstallZip", ex.toString())
            showAlert(R.string.info_pack_invalid_title,
                resources.getString(R.string.info_pack_invalid_title) + "\nCorrupted File.\n" +
                        ex.toString().substring(0, 256.coerceAtMost(ex.toString().length))
            ) { _, _ -> finish() }
            return
        } catch (ex: Exception) {
            Log.w("InstallZip", ex.toString())
            Sentry.captureException(ex)
            showAlert(R.string.info_pack_invalid_title,
                resources.getString(R.string.info_pack_invalid) + "\nUnhandled Exception.\n" +
                        ex.toString().substring(0, 256.coerceAtMost(ex.toString().length))
            ) { _, _ -> finish() }
            return
        }
    }

    private fun showAlert(@StringRes titleId: Int?, message: String, listener: DialogInterface.OnClickListener?) {
        val builder = AlertDialog.Builder(this)
        if (titleId != null) builder.setTitle(titleId)
        builder.setMessage(message)
        builder.setPositiveButton(android.R.string.ok, listener)
        if (listener != null) builder.setCancelable(false)
        builder.show()
    }

}