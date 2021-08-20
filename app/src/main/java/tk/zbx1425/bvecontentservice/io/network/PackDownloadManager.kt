package tk.zbx1425.bvecontentservice.io.network

import android.content.Context
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.getPreference

object PackDownloadManager {

    const val LOGCAT_TAG = "BCSDownloadManager"
    val MAGIC_UPDATE = PackageMetadata("__SELF_UPDATE")

    var useFetchDM : Boolean = false

    fun startDownload(
        metadata: PackageMetadata, url: String,
        referer: String? = null, cookie: String? = null
    ): Boolean {
        return if (useFetchDM) {
            FetchDownloadManager.startDownload(metadata, url, referer, cookie)
        } else {
            AndroidDownloadManager.startDownload(metadata, url, referer, cookie)
        }
    }

    fun abortDownload(metadata: PackageMetadata): Boolean {
        return if (useFetchDM) {
            FetchDownloadManager.abortDownload(metadata)
        } else {
            AndroidDownloadManager.abortDownload(metadata)
        }
    }

    fun isDownloading(metadata: PackageMetadata): Boolean {
        return if (useFetchDM){
            FetchDownloadManager.isDownloading(metadata)
        } else {
            AndroidDownloadManager.isDownloading(metadata)
        }
    }

    fun register(context: Context) {
        useFetchDM = getPreference("useFetch", true)
        FetchDownloadManager.syncDownloadMap()
        AndroidDownloadManager.register(context)
    }

    fun setHandler(
        metadata: PackageMetadata,
        finishHandler: ((succeed: Boolean) -> Unit)?, progressHandler: ((bytesDownloaded: Long, bytesTotal: Long) -> Unit)?
    ) {
        if (useFetchDM) {
            FetchDownloadManager.setHandler(metadata, finishHandler, progressHandler)
        } else {
            AndroidDownloadManager.setHandler(metadata, finishHandler, progressHandler)
        }
    }
}