package tk.zbx1425.bvecontentservice.io.network

import Identification
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import com.tonyodev.fetch2.*
import com.tonyodev.fetch2core.DownloadBlock
import com.tonyodev.fetch2core.Extras
import com.tonyodev.fetch2core.FetchLogger
import com.tonyodev.fetch2core.Func
import com.tonyodev.fetch2okhttp.OkHttpDownloader
import okhttp3.Credentials
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.BuildConfig
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.io.PackListManager
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.telemetry.DownloadTelemetryEvent
import java.io.*
import java.util.Date
import kotlin.system.exitProcess

object FetchDownloadManager {

    const val LOGCAT_TAG = "BCSDownloadManager"
    const val MAGIC_UPDATE = "__SELF_UPDATE"
    val downloadingMap = HashMap<String, Int>()
    val handlerMap = HashMap<String, Pair<((succeed: Boolean) -> Unit)?, ((bytesDownloaded: Long, bytesTotal: Long) -> Unit)?>>()

    private val fetchConfiguration = FetchConfiguration.Builder(ApplicationContext.context)
        .setDownloadConcurrentLimit(24)
        .enableLogging(true)
        .setLogger(FetchLogger(true, "Fetch"))
        .setHttpDownloader(OkHttpDownloader(HttpHelper.client))
        .enableRetryOnNetworkGain(true)
        .setAutoRetryMaxAttempts(5)
        .build()

    private val fetchListener: FetchListener = object : FetchListener {
        override fun onAdded(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Added")
        }

        override fun onCancelled(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Cancelled")
            fetch.delete(download.id) //Make it simple & dirty
            downloadingMap.remove(download.extras.getString("VSID", ""))
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(false)
            }
        }

        override fun onCompleted(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Completed")
            Toast.makeText(
                ApplicationContext.context, String.format(
                    ApplicationContext.context.resources.getText(R.string.info_download_finished).toString(),
                    download.extras.getString("Name", ""), ""
                ), Toast.LENGTH_LONG
            ).show()
            DownloadTelemetryEvent("COMPLETE", download).send()
            fetch.remove(download.id)
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            val targetFile = PackLocalManager.getLocalFileByVSID(VSID)
            val tempFile = File(
                ApplicationContext.context.getExternalFilesDir("downloadCache"),
                PackLocalManager.getLocalTempFile(VSID).name
            )
            if (VSID != MAGIC_UPDATE) {
                Log.i(AndroidDownloadManager.LOGCAT_TAG, "Moving file to " + targetFile.absolutePath)
                tempFile.renameTo(PackLocalManager.getLocalFileByVSID(VSID))
            }
            downloadingMap.remove(download.extras.getString("VSID", ""))
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(true)
            }
        }

        override fun onDeleted(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Deleted")
            if (downloadingMap.remove(download.extras.getString("VSID", "")) != null) {
                Toast.makeText(
                    ApplicationContext.context, String.format(
                        ApplicationContext.context.resources.getText(R.string.info_download_aborted).toString(),
                        download.extras.getString("Name", ""), ""
                    ), Toast.LENGTH_LONG
                ).show()
                DownloadTelemetryEvent("ABORT", download).send()
                val VSID = download.extras.getString("VSID", "BULLSHIT")
                if (handlerMap.contains(VSID)) {
                    handlerMap[VSID]?.first?.invoke(false)
                }
            }
            fetch.remove(download.id)
        }

        override fun onDownloadBlockUpdated(download: Download, downloadBlock: DownloadBlock, totalBlocks: Int) {

        }

        override fun onError(download: Download, error: Error, throwable: Throwable?) {
            Toast.makeText(
                ApplicationContext.context, String.format(
                    ApplicationContext.context.resources.getText(R.string.info_download_failed).toString(),
                    download.extras.getString("Name", ""), error.throwable?.message ?: ""
                ), Toast.LENGTH_LONG
            ).show()
            DownloadTelemetryEvent("ERROR", download,
                error.throwable?.message + "\n" + error.httpResponse?.errorResponse).send()
            Log.e(LOGCAT_TAG, download.id.toString() + " Failed")
            error.throwable?.printStackTrace()
            Log.e(LOGCAT_TAG, error.throwable?.message ?: "")
            Log.e(LOGCAT_TAG, error.httpResponse?.errorResponse ?: "")
            downloadingMap.remove(download.extras.getString("VSID", ""))
            fetch.delete(download.id)
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(false)
            }
        }

        override fun onPaused(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Paused. deleting")
            fetch.delete(download.id) //Make it simple & dirty, No need to pause a download
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            downloadingMap.remove(download.extras.getString("VSID", ""))
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(false)
            }
        }

        override fun onProgress(download: Download, etaInMilliSeconds: Long, downloadedBytesPerSecond: Long) {
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.second?.invoke(download.downloaded, download.total)
            }
        }

        override fun onQueued(download: Download, waitingOnNetwork: Boolean) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Queued")
        }

        override fun onRemoved(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Removed.")
            downloadingMap.remove(download.extras.getString("VSID", ""))
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(false)
            }
            //fetch.delete(download.id) //Make it simple & dirty
        }

        override fun onResumed(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Resumed")
        }

        override fun onStarted(download: Download, downloadBlocks: List<DownloadBlock>, totalBlocks: Int) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Started")
            Toast.makeText(
                ApplicationContext.context, String.format(
                    ApplicationContext.context.resources.getText(R.string.info_download_started)
                        .toString()/*, download.extras.getString("Name", "Unknown")*/
                ), Toast.LENGTH_SHORT
            ).show()
            val VSID = download.extras.getString("VSID", "BULLSHIT")
            if (handlerMap.contains(VSID)) {
                handlerMap[VSID]?.first?.invoke(false)
            }
        }

        override fun onWaitingNetwork(download: Download) {
            Log.i(LOGCAT_TAG, download.id.toString() + " Waiting for network...")
        }

    }
    val fetch = Fetch.getInstance(fetchConfiguration).addListener(
        fetchListener
    )

    fun isDownloading(metadata: PackageMetadata): Boolean {
        return downloadingMap.containsKey(metadata.VSID)
    }

    fun setHandler(
        metadata: PackageMetadata,
        finishHandler: ((succeed: Boolean) -> Unit)?, progressHandler: ((bytesDownloaded: Long, bytesTotal: Long) -> Unit)?
    ) {
        if (!handlerMap.contains(metadata.VSID)) {
            handlerMap[metadata.VSID] = Pair(finishHandler, progressHandler)
        } else {
            handlerMap[metadata.VSID] = Pair(finishHandler, progressHandler)
        }
    }

    fun syncDownloadMap() {
        fetch.getDownloads(Func {
            downloadingMap.clear()
            for (download in it) {
                downloadingMap[download.extras.getString("VSID", "")] = download.id
            }
        })
    }

    const val FETCH_VER : String = "3.1.6"

    fun startDownload(metadata: PackageMetadata, url: String, referer: String? = null, cookie: String? = null): Boolean {
        if (downloadingMap.containsKey(metadata.VSID)) return true
        Log.i(LOGCAT_TAG, "Not in VSID-db, starting")
        try {
            PackLocalManager.ensureHmmsimDir()
            val tempFile = File(
                ApplicationContext.context.getExternalFilesDir("downloadCache"),
                PackLocalManager.getLocalTempFile(metadata.VSID).name
            )
            if (tempFile.exists()) tempFile.delete()
            //Log.i(LOGCAT_TAG, url)
            if (metadata.Source.DevSpec.Throttle < 0) throw IOException("Could not establish connection to server!")
            val request = Request(url, tempFile.absolutePath)
            request.headers.clear()
            request.addHeader("User-Agent", HttpHelper.deviceUA)
            request.addHeader("Referer", referer ?: (if (metadata.Referer != "") metadata.Referer else HttpHelper.REFERER))
            request.addHeader("X-BCS-Fetch", FETCH_VER)
            if (cookie != null) request.addHeader("cookie", cookie)
            request.addHeader("X-BCS-UUID", Identification.deviceID)
            request.addHeader("X-BCS-CHECKSUM", Identification.getChecksum(metadata))
            request.addHeader("X-BCS-VERSION", BuildConfig.VERSION_NAME)
            request.extras = Extras(
                mapOf(
                    "VSID" to metadata.VSID, "Name" to metadata.Name, "ID" to metadata.ID,
                    "StartTime" to Date().time.toString(),
                    "Throttle" to metadata.Source.DevSpec.Throttle.toString()
                )
            )
            when (metadata.Source.APIType) {
                "httpBasicAuth" -> {
                    val credential: String =
                        Credentials.basic(metadata.Source.Username, metadata.Source.Password)
                    request.addHeader("Authorization", credential)
                }
            }
            Log.i("BCSDownload", request.toString())
            fetch.enqueue(request,
                { updatedRequest: Request ->
                    downloadingMap[metadata.VSID] = updatedRequest.id
                    if (handlerMap.contains(metadata.VSID)) {
                        handlerMap[metadata.VSID]?.first?.invoke(false)
                    }
                },
                { error: Error ->
                    throw error.throwable ?: RuntimeException("Something wrong during downloading")
                }
            )
            Log.i(LOGCAT_TAG, "Download started")
            return true
        } catch (ex: Exception) {
            Log.e(LOGCAT_TAG, "Download Fail", ex)
            ex.printStackTrace()
            return false
        }
    }

    fun abortDownload(metadata: PackageMetadata): Boolean {
        if (!downloadingMap.containsKey(metadata.VSID)) return false
        try {
            //According to the documentation pausing is stopping?
            fetch.delete(downloadingMap[metadata.VSID]!!)
            downloadingMap.remove(metadata.VSID)
            Log.i(LOGCAT_TAG, "Download aborted " + metadata.VSID)
        } catch (ex: Exception) {
            Log.e(LOGCAT_TAG, "Cannot abort", ex)
            ex.printStackTrace()
            return false
        }
        return true
    }

    @Throws(IOException::class)
    fun copy(src: InputStream, dst: File) {
        try {
            val out: OutputStream = FileOutputStream(dst)
            try { // Transfer bytes from in to out
                val buf = ByteArray(1024)
                var len: Int
                while (src.read(buf).also { len = it } > 0) {
                    out.write(buf, 0, len)
                }
            } finally {
                out.close()
            }
        } finally {
            src.close()
        }
    }
}