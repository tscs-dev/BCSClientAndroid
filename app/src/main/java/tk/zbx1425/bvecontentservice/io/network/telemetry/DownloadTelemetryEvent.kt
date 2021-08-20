package tk.zbx1425.bvecontentservice.io.network.telemetry

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.database.Cursor
import com.tonyodev.fetch2.Download
import okhttp3.internal.toLongOrDefault
import org.json.JSONObject
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.AndroidDownloadManager
import java.util.Date
import kotlin.math.roundToInt

class DownloadTelemetryEvent : TelemetryEvent {

    private val status: String
    private val library: String
    private val pkgVsId: String
    private val url: String
    private val duration: Long
    private val downloaded: Long
    private val total: Long
    private val extra: String

    constructor(status: String, fetchDownload: Download, extra: String = "") : super("download") {
        this.status = status
        this.library = "fetch"
        this.pkgVsId = fetchDownload.extras.getString("VSID", "")
        this.url = fetchDownload.url
        this.duration = (Date().time - fetchDownload.extras.getString("StartTime", "0")
            .toLongOrDefault(0)) / 1000
        this.downloaded = fetchDownload.downloaded
        this.total = fetchDownload.total
        this.extra = extra
    }

    @SuppressLint("Range")
    constructor(status: String, dmId: Long, extra: String = "") : super("download") {
        this.status = status
        this.library = "android"
        val dm: DownloadManager =
            AndroidDownloadManager.downloadManager ?: throw NullPointerException("Cannot get downloadManager")
        val query = DownloadManager.Query()
        val cursor: Cursor = dm.query(query.setFilterById(dmId))
        if (cursor.moveToFirst()) {
            pkgVsId = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION))
            url = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_URI))
            duration = (Date().time - (AndroidDownloadManager.startTimeMap[pkgVsId] ?: 0)) / 1000
            downloaded = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            total = cursor.getLong(cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            cursor.close()
        } else {
            Log.e(AndroidDownloadManager.LOGCAT_TAG, "Cannot move cursor, maybe finished")
            pkgVsId = ""
            url = ""
            duration = 0
            downloaded = 0
            total = 0
        }

        this.extra = extra
    }

    override fun writePayload(jsonObject: JSONObject) {
        super.writePayload(jsonObject)
        jsonObject.put("status", status)
        jsonObject.put("pkg_vs_id", pkgVsId)
        jsonObject.put("url", url)
        jsonObject.put("duration", duration)
        jsonObject.put("downloaded", downloaded)
        jsonObject.put("total", total)
        jsonObject.put("extra", extra)
    }
}