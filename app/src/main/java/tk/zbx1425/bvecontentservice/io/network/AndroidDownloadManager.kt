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

package tk.zbx1425.bvecontentservice.io.network

import Identification
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.widget.Toast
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
import kotlin.collections.set


object AndroidDownloadManager {

    const val LOGCAT_TAG = "BCSDownloadManager"
    const val CALLBACK_INTERVAL = 1000L
    val MAGIC_UPDATE = PackageMetadata("__SELF_UPDATE")
    val handlerMap = HashMap<String, Pair<((succeed: Boolean) -> Unit)?, ((bytesDownloaded: Long, bytesTotal: Long) -> Unit)?>>()
    val startTimeMap = HashMap<String, Long>()
    val handler = Handler()
    var downloadManager: DownloadManager? = null
    var contentResolver: ContentResolver? = null

    class CompleteReceiver : BroadcastReceiver() {
        @SuppressLint("Range")
        override fun onReceive(context: Context?, intent: Intent) {
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            Log.i(LOGCAT_TAG, "Download completed " + id)
            val dm: DownloadManager =
                downloadManager ?: throw NullPointerException("Cannot get downloadManager")
            val query = DownloadManager.Query()
            val cursor: Cursor = dm.query(query.setFilterById(id))
            if (cursor.moveToFirst()) {
                val targetVSID = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION))
                val targetFile = PackLocalManager.getLocalFileByVSID(targetVSID)
                Log.i(
                    LOGCAT_TAG,
                    "Received status " + cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))
                )
                when (cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val localFileUri = Uri.parse(
                            cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI))
                        )
                        /*val localFile = contentResolver?.openInputStream(localFileUri)
                            ?: throw java.lang.NullPointerException("Failed get ContentResolver")*/
                        val tempFile = File(
                            ApplicationContext.context.getExternalFilesDir("downloadCache"),
                            PackLocalManager.getLocalTempFile(targetVSID).name
                        )
                        Log.i(LOGCAT_TAG, "Downloaded file at " + localFileUri.toString())

                        if (targetVSID != MAGIC_UPDATE.VSID) {
                            Log.i(LOGCAT_TAG, "Moving file to " + targetFile.absolutePath)
                            /*if (!targetFile.exists()) targetFile.createNewFile()
                        copy(localFile, targetFile)*/
                            tempFile.renameTo(PackLocalManager.getLocalFileByVSID(targetVSID))
                            //Log.i(LOGCAT_TAG, "Removing cache file")
                            //contentResolver!!.delete(localFileUri, null, null)
                            DownloadTelemetryEvent("COMPLETE", id).send()
                            dm.remove(id)
                        }
                        Toast.makeText(
                            ApplicationContext.context, String.format(
                                ApplicationContext.context.resources.getText(R.string.info_download_finished).toString(),
                                targetVSID
                            ), Toast.LENGTH_SHORT
                        ).show()
                        handlerMap[targetVSID]?.first?.invoke(true)
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_REASON))
                        Toast.makeText(
                            ApplicationContext.context, String.format(
                                ApplicationContext.context.resources.getText(R.string.info_download_failed).toString(),
                                targetVSID, reason
                            ), Toast.LENGTH_SHORT
                        ).show()
                        DownloadTelemetryEvent("ERROR", id, reason.toString()).send()

                        Log.e(LOGCAT_TAG, "Download failed " + id + " " + cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_REASON)))
                        handlerMap[targetVSID]?.first?.invoke(false)
                        dm.remove(id)
                    }
                }
                cursor.close()
            } else {
                Log.e(LOGCAT_TAG, "Cannot query DownloadManager Cursor")
            }
        }
    }

    fun register(context: Context) {
        downloadManager = context.applicationContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        contentResolver = context.applicationContext.contentResolver
        Log.i(LOGCAT_TAG, "Manager and Receiver registered")
    }

    fun setHandler(
        metadata: PackageMetadata,
        finishHandler: ((succeed: Boolean) -> Unit)?, progressHandler: ((bytesDownloaded: Long, bytesTotal: Long) -> Unit)?
    ) {
        if (!handlerMap.contains(metadata.VSID)) {
            handlerMap[metadata.VSID] = Pair(finishHandler, progressHandler)
            registerIntervalCallback(metadata)
        } else {
            handlerMap[metadata.VSID] = Pair(finishHandler, progressHandler)
        }
    }

    fun startDownload(
        metadata: PackageMetadata, url: String,
        referer: String? = null, cookie: String? = null
    ): Boolean {
        if (metadata.DevSpec.Throttle < 0) return false
        Log.i(LOGCAT_TAG, "Trying download manager...")
        val dm: DownloadManager = downloadManager ?: return false
        Log.i(LOGCAT_TAG, "Got download manager")
        if (isDownloading(metadata)) return true
        Log.i(LOGCAT_TAG, "Not in VSID-db, starting")

        try {
            PackLocalManager.ensureHmmsimDir()
            Log.i(LOGCAT_TAG, url)

            val tempFile = File(
                ApplicationContext.context.getExternalFilesDir("downloadCache"),
                PackLocalManager.getLocalTempFile(metadata.VSID).name
            )
            if (tempFile.exists()) tempFile.delete()

            val request =
                DownloadManager.Request(Uri.parse(url))
                    .setTitle(metadata.Name) // Title of the Download Notification
                    .setDescription(metadata.VSID) // Description of the Download Notification
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE) // Visibility of the download Notification
                    .setDestinationInExternalFilesDir(
                        ApplicationContext.context,
                        "downloadCache", PackLocalManager.getLocalTempFile(metadata.VSID).name
                    )
            //.setDestinationUri(Uri.fromFile(file)) // Uri of the destination file
            /*.setAllowedOverMetered(true) // Set if download is allowed on Mobile network
            .setAllowedOverRoaming(true) // Set if download is allowed on roaming network*/
            request.setMimeType("application/octet-stream")
            request.addRequestHeader("User-Agent", HttpHelper.deviceUA)
            request.addRequestHeader("Referer", referer ?: HttpHelper.REFERER)
            request.addRequestHeader("cookie", cookie)
            request.addRequestHeader("X-BCS-UUID", Identification.deviceID)
            request.addRequestHeader("X-BCS-CHECKSUM", Identification.getChecksum(metadata))
            request.addRequestHeader("X-BCS-VERSION", BuildConfig.VERSION_NAME)
            request.addRequestHeader("X-BCS-Throttle", metadata.DevSpec.Throttle.toString())
            when (metadata.Source.APIType) {
                "httpBasicAuth" -> {
                    val credential: String =
                        Credentials.basic(metadata.Source.Username, metadata.Source.Password)
                    request.addRequestHeader("Authorization", credential)
                }
            }
            Log.i(LOGCAT_TAG, HttpHelper.deviceUA + " " + referer + " " + cookie)
            startTimeMap[metadata.VSID] = Date().time
            val downloadID = dm.enqueue(request)
            registerIntervalCallback(metadata)
            Log.i(LOGCAT_TAG, "Download started " + downloadID)
            return true
        } catch (ex: Exception) {
            Log.i(LOGCAT_TAG, ex.message ?: "")
            ex.printStackTrace()
            return false
        }
    }

    private fun registerIntervalCallback(metadata: PackageMetadata) {
        val dm: DownloadManager = downloadManager ?: return
        val id: Long = getDownloadId(metadata)
        if (id < 0) return
        handler.postDelayed(object : Runnable {
            @SuppressLint("Range")
            override fun run() {
                val query = DownloadManager.Query()
                val cursor: Cursor? = dm.query(query.setFilterById(id))
                if (cursor != null && cursor.moveToFirst()) {
                    val bytesDownloaded: Long =
                        cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val bytesTotal: Long =
                        cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val status = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS))
                    if (status != DownloadManager.STATUS_FAILED && status != DownloadManager.STATUS_SUCCESSFUL) {
                        handlerMap[metadata.VSID]?.second?.invoke(bytesDownloaded, bytesTotal)
                        handler.postDelayed(this, CALLBACK_INTERVAL)
                    }
                    cursor.close()
                } else {
                    Log.e(LOGCAT_TAG, "Cannot move cursor, maybe finished")
                    handlerMap[metadata.VSID]?.first?.invoke(false)
                }
            }
        }, CALLBACK_INTERVAL)
    }

    fun abortDownload(metadata: PackageMetadata): Boolean {
        val dm: DownloadManager = downloadManager ?: return false
        val id: Long = getDownloadId(metadata)
        if (id < 0) return false
        try {
            DownloadTelemetryEvent("ABORT", id).send()
            dm.remove(id)
            handlerMap[metadata.VSID]?.first?.invoke(false)
            Log.i(LOGCAT_TAG, "Download aborted " + metadata.VSID + "id" + id)

            return true
        } catch (ex: Exception) {
            ex.printStackTrace()
            return false
        }
    }

    fun isDownloading(metadata: PackageMetadata): Boolean {
        return getDownloadId(metadata) >= 0
    }

    @SuppressLint("Range")
    fun getDownloadId(metadata: PackageMetadata): Long {
        val dm: DownloadManager =
            downloadManager ?: throw NullPointerException("Cannot get downloadManager")
        val query = DownloadManager.Query()
        val cursor: Cursor = dm.query(
            query.setFilterByStatus(
                DownloadManager.STATUS_RUNNING
                        or DownloadManager.STATUS_PENDING or DownloadManager.STATUS_PAUSED
            )
        ) ?: return -1
        //Log.i("BCSDebug", "Querying Id for "+metadata.VSID)
        while (cursor.moveToNext()) {
            val targetVSID = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION))
            if (targetVSID == metadata.VSID) {
                val id = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_ID))
                val state = cursor.getInt(cursor.getColumnIndex((DownloadManager.COLUMN_STATUS)))
                cursor.close()
                //Log.i("BCSDebug", "Query resulted in "+id+" state "+state)
                return id
            }
        }
        cursor.close()
        //Log.i("BCSDebug", "Query suggested Not downloading")
        return -1
    }

    @Throws(IOException::class)
    fun copy(src: InputStream, dst: File) {
        try {
            val out: OutputStream = FileOutputStream(dst)
            try { // Transfer bytes from in to out
                val buf = ByteArray(4096)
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